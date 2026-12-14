$ErrorActionPreference = "Stop"

$SdkRoot = "$env:LOCALAPPDATA\Android\Sdk"
$BuildTools = "$SdkRoot\build-tools\35.0.1"
$AndroidJar = "$SdkRoot\platforms\android-35\android.jar"

$AppDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Split-Path -Parent $AppDir
$BuildDir = "$AppDir\build"
$AssetsDir = "$BuildDir\assets"
$ResZip = "$BuildDir\res.zip"
$GenDir = "$BuildDir\gen"
$ClassesDir = "$BuildDir\classes"
$DexDir = "$BuildDir\dex"
$Keystore = "$AppDir\indiadst.keystore"
$OutApk = "$AppDir\india-dst-v1.2.0.apk"

Remove-Item $BuildDir -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $AssetsDir, $GenDir, $ClassesDir, $DexDir | Out-Null
Copy-Item "$RootDir\www\index.html" "$AssetsDir\index.html" -Force

if (-not (Test-Path $Keystore)) {
    & keytool -genkeypair -v -keystore $Keystore -storepass android123 -keypass android123 -alias indiadst -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Vijay Prakash, O=IndiaDST, C=IN" | Out-Null
}

# 1. Compile resources -> res.zip
& "$BuildTools\aapt2.exe" compile --dir "$AppDir\res" -o $ResZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

# 2. Link manifest + resources + assets -> base.apk + R.java
& "$BuildTools\aapt2.exe" link -o "$BuildDir\base.apk" --manifest "$AppDir\AndroidManifest.xml" -I $AndroidJar -A $AssetsDir --java $GenDir $ResZip --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

# 3. Compile Java (including generated R.java) -> class files (Java 8 bytecode)
$JavaFiles = @(Get-ChildItem "$AppDir\src", $GenDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
& javac --release 8 -cp $AndroidJar -d $ClassesDir $JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

# 4. Dex class files
$ClassFiles = Get-ChildItem $ClassesDir -Recurse -Filter "*.class" | ForEach-Object { $_.FullName }
& "$BuildTools\d8.bat" --min-api 24 --lib $AndroidJar --output $DexDir $ClassFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

# 5. Add classes.dex into base.apk
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$BuildDir\base.apk", [System.IO.Compression.ZipArchiveMode]::Update)
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$DexDir\classes.dex", "classes.dex") | Out-Null
$zip.Dispose()

# 6. Zipalign + Sign APK
& "$BuildTools\zipalign.exe" -f -p 4 "$BuildDir\base.apk" "$BuildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

& "$BuildTools\apksigner.bat" sign --ks $Keystore --ks-pass pass:android123 --key-pass pass:android123 --ks-key-alias indiadst --out $OutApk "$BuildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Remove-Item $BuildDir -Recurse -Force -ErrorAction SilentlyContinue
Write-Output "APK BUILT: $OutApk ($([Math]::Round((Get-Item $OutApk).Length / 1KB, 1)) KB)"

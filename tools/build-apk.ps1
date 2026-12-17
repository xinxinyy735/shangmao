# Build a debug APK without Gradle/AGP: aapt2 + javac + d8 + zipalign + apksigner
# NOTE: keep this file ASCII-only. Windows PowerShell 5.1 reads .ps1 as ANSI and
# non-ASCII bytes in comments can eat the following line.
$ErrorActionPreference = 'Continue'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$tool = "$root\.toolchain"
$sdk  = "$tool\sdk"
$jdk  = (Get-ChildItem "$tool\jdk" -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$sdk\build-tools\34.0.0;$env:PATH"

$BT   = "$sdk\build-tools\34.0.0"
$AJ   = "$sdk\platforms\android-34\android.jar"
$app  = "$root\android\app\src\main"
$work = "$root\build"
$outApk = "$root\android\Tgu-Shangmao-1.83.0-debug.apk"

Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path "$work\flat", "$work\gen", "$work\classes", "$work\dex" | Out-Null

Write-Host '[1/7] aapt2 compile'
& "$BT\aapt2.exe" compile --dir "$app\res" -o "$work\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }
Expand-Archive "$work\res.zip" "$work\flat" -Force
$flats = @(Get-ChildItem "$work\flat" -Filter *.flat -Recurse | ForEach-Object { $_.FullName })

Write-Host ('[2/7] aapt2 link (' + $flats.Count + ' flat files)')
# AGP 8 forbids "package" in the source manifest; the CLI pipeline needs it, so patch a temp copy.
$raw = [System.IO.File]::ReadAllText("$app\AndroidManifest.xml", [System.Text.Encoding]::UTF8)
$raw = $raw.Replace('<manifest ', '<manifest package="cn.tgu.schedule.Yxin" ')
[System.IO.File]::WriteAllText("$work\AndroidManifest.xml", $raw, (New-Object System.Text.UTF8Encoding($false)))
& "$BT\aapt2.exe" link -o "$work\base.apk" -I $AJ --manifest "$work\AndroidManifest.xml" `
    --java "$work\gen" --min-sdk-version 23 --target-sdk-version 34 `
    --version-code 179 --version-name "1.83.0" --auto-add-overlay $flats
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '[3/7] javac'
$srcs = @(Get-ChildItem "$app\java" -Filter *.java -Recurse | ForEach-Object { $_.FullName })
$srcs += @(Get-ChildItem "$work\gen" -Filter *.java -Recurse | ForEach-Object { $_.FullName })
& "$jdk\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath $AJ -classpath "$AJ;$root\android\libs\zxing-core-3.5.3.jar" -d "$work\classes" $srcs 2> "$work\javac.log"
if ($LASTEXITCODE -ne 0) {
    Get-Content "$work\javac.log" | Select-Object -Last 25
    throw 'javac failed'
}

Write-Host '[4/7] d8'
# 类一多，命令行会超 8191 字符，先把 class 打成 jar 再交给 d8
Push-Location "$work\classes"
& "$jdk\bin\jar.exe" cf "$work\classes.jar" .
Pop-Location
& "$BT\d8.bat" --lib $AJ --min-api 23 --output "$work\dex" "$work\classes.jar" "$root\android\libs\zxing-core-3.5.3.jar"
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '[5/7] add assets + classes.dex'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$work\base.apk", 'Update')
# aapt2 -A on Windows writes "assets\www\index.html"; add entries ourselves with forward slashes
$assetRoot = (Resolve-Path "$app\assets").Path
 # aapt2 may already carry a stale assets entry: drop it before adding
 Get-ChildItem $assetRoot -Recurse -File | ForEach-Object {
   $relTest = $_.FullName.Substring($assetRoot.Length + 1).Replace('\', '/');
   $nameTest = "assets/$relTest";
   $old = $zip.GetEntry($nameTest);
   if ($old) { $zip.Delete($old) }
 }
Get-ChildItem $assetRoot -Recurse -File | ForEach-Object {
    $rel = $_.FullName.Substring($assetRoot.Length + 1).Replace('\', '/')
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, "assets/$rel") | Out-Null
}
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$work\dex\classes.dex", 'classes.dex') | Out-Null
$zip.Dispose()

Write-Host '[6/7] zipalign'
& "$BT\zipalign.exe" -f 4 "$work\base.apk" "$work\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '[7/7] sign'
$ks = "$root\android\signing\tgu-debug.jks"
if (!(Test-Path $ks)) {
    New-Item -ItemType Directory -Force -Path (Split-Path $ks) | Out-Null
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $ks -storepass android -keypass android `
        -alias tgu -keyalg RSA -keysize 2048 -validity 10000 `
        -dname "CN=Tgu Debug, O=Tgu, C=CN" 2>&1 | Out-Null
}
if (Test-Path $outApk) { Remove-Item $outApk -Force }
& "$BT\apksigner.bat" sign --ks $ks --ks-key-alias tgu --ks-pass pass:android --key-pass pass:android --out $outApk "$work\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }
& "$BT\apksigner.bat" verify --print-certs $outApk | Select-Object -First 4

Get-Item $outApk | ForEach-Object { 'APK: ' + $_.FullName + '  ' + [math]::Round($_.Length / 1MB, 2) + ' MB' }

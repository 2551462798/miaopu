param([string]$Ecj="",[string]$Jdk=$env:JAVA_HOME,[string]$Sdk=$env:ANDROID_HOME,[string]$Bt="$Sdk/build-tools/35.0.0",[string]$Platform="$Sdk/platforms/android-35",[string]$Out="$PSScriptRoot/build")
$ErrorActionPreference="Stop"
Push-Location -LiteralPath $PSScriptRoot
$originalPass = $env:MP_STORE_PASS
try {

$Bt=(Resolve-Path $Bt).Path
$Jdk=(Resolve-Path $Jdk).Path
$Jar=(Resolve-Path "$Platform/android.jar").Path
New-Item -ItemType Directory -Force "$Out/classes","$Out/dex" | Out-Null
$Out=(Resolve-Path $Out).Path
function Assert-BuildStep { if($LASTEXITCODE -ne 0){throw "Build step failed with exit code $LASTEXITCODE"} }
& "$Bt/aapt2.exe" compile --dir res -o "$Out/res.zip"
Assert-BuildStep
& "$Bt/aapt2.exe" link -I $Jar --manifest AndroidManifest.xml -A "$PSScriptRoot/../docs" -o "$Out/base.apk" "$Out/res.zip"
Assert-BuildStep
$sources = @(Get-ChildItem "$PSScriptRoot/src/*.java" | ForEach-Object FullName)
if ($Ecj) {
    & "$Jdk/bin/java.exe" -jar $Ecj -nowarn --release 8 -encoding UTF-8 -classpath $Jar -d "$Out/classes" @sources
} else {
    & "$Jdk/bin/javac.exe" --release 8 -encoding UTF-8 -classpath $Jar -d "$Out/classes" @sources
}
Assert-BuildStep
& "$Jdk/bin/jar.exe" cf "$Out/code.jar" -C "$Out/classes" .
Assert-BuildStep
& "$Jdk/bin/java.exe" -cp "$Bt/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $Jar --output "$Out/dex" "$Out/code.jar"
Assert-BuildStep
Push-Location "$Out/dex"
try { & "$Bt/aapt.exe" add "$Out/base.apk" classes.dex; Assert-BuildStep } finally { Pop-Location }
& "$Bt/zipalign.exe" -f 4 "$Out/base.apk" "$Out/aligned.apk"
Assert-BuildStep
if (!$env:MP_STORE_PASS) {
    $passwordFile = Join-Path $Out 'local-password.txt'
    if (!(Test-Path "$Out/local.jks") -and !(Test-Path $passwordFile)) {
        [IO.File]::WriteAllText($passwordFile, [guid]::NewGuid().ToString('N'))
    }
    if (!(Test-Path $passwordFile)) { throw 'Set MP_STORE_PASS for the existing key.' }
    $env:MP_STORE_PASS = [IO.File]::ReadAllText($passwordFile).Trim()
}
if(!(Test-Path "$Out/local.jks")){
    & "$Jdk/bin/keytool.exe" -genkeypair -keystore "$Out/local.jks" -alias local -keyalg RSA -keysize 3072 -validity 10000 -storepass:env MP_STORE_PASS -keypass:env MP_STORE_PASS -dname "CN=Miaopu Local"
    Assert-BuildStep
}
& "$Jdk/bin/java.exe" -jar "$Bt/lib/apksigner.jar" sign --ks "$Out/local.jks" --ks-pass env:MP_STORE_PASS --v4-signing-enabled false --out "$Out/Miaopu.apk" "$Out/aligned.apk"
Assert-BuildStep
& "$Jdk/bin/java.exe" -jar "$Bt/lib/apksigner.jar" verify --verbose "$Out/Miaopu.apk"
Assert-BuildStep
& "$Bt/zipalign.exe" -c 4 "$Out/Miaopu.apk"
Assert-BuildStep
& "$Bt/aapt.exe" dump badging "$Out/Miaopu.apk"
Assert-BuildStep
} finally { $env:MP_STORE_PASS = $originalPass; Pop-Location }

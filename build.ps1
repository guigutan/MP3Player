param([string]$SdkRoot = "$PSScriptRoot\.toolchain", [string]$JavaHome = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (!$JavaHome) {
    $candidate = 'C:\Program Files\Android\jdk\jdk-8.0.302.8-hotspot\jdk8u302-b08'
    if (Test-Path "$candidate\bin\javac.exe") { $JavaHome = $candidate }
    else { throw '请用 -JavaHome 指定 JDK 8 或更高版本。' }
}
$env:JAVA_HOME = $JavaHome
$env:PATH = "$JavaHome\bin;$env:PATH"
$platform = Get-ChildItem $SdkRoot -Filter android.jar -Recurse | Select-Object -First 1
$aapt = Get-ChildItem $SdkRoot -Filter aapt.exe -Recurse | Select-Object -First 1
if (!$platform -or !$aapt) { throw '缺少 Android SDK Platform 29+ 或 Build Tools 29.0.3+，请用 -SdkRoot 指定 SDK 目录。' }
$bt = $aapt.DirectoryName
function Invoke-Checked([string]$File, [string[]]$Arguments) {
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$File 执行失败：$LASTEXITCODE" }
}
New-Item -ItemType Directory -Force build\classes,build\dex,downloads,.signing | Out-Null
Invoke-Checked "$bt\aapt.exe" @('package','-f','-M','app\src\main\AndroidManifest.xml','-S','app\src\main\res','-I',$platform.FullName,'-F','build\resources.apk')
$sources = @(Get-ChildItem app\src\main\java -Filter *.java -Recurse | ForEach-Object FullName)
Invoke-Checked "$JavaHome\bin\javac.exe" (@('-encoding','UTF-8','-source','8','-target','8','-classpath',$platform.FullName,'-d','build\classes') + $sources)
Invoke-Checked "$JavaHome\bin\jar.exe" @('cf','build\classes.jar','-C','build\classes','.')
Invoke-Checked "$JavaHome\bin\java.exe" @('-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--min-api','23','--lib',$platform.FullName,'--output','build\dex','build\classes.jar')
Copy-Item build\resources.apk build\unsigned.apk -Force
Push-Location build\dex
try { Invoke-Checked "$bt\aapt.exe" @('add','..\unsigned.apk','classes.dex') } finally { Pop-Location }
Invoke-Checked "$bt\zipalign.exe" @('-f','4','build\unsigned.apk','build\aligned.apk')
if (!(Test-Path .signing\local.jks)) {
    Invoke-Checked "$JavaHome\bin\keytool.exe" @('-genkeypair','-keystore','.signing\local.jks','-storepass','listenloop-local','-keypass','listenloop-local','-alias','listenloop','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=ListenLoop Local Build')
}
Invoke-Checked "$JavaHome\bin\java.exe" @('-jar',"$bt\lib\apksigner.jar",'sign','--ks','.signing\local.jks','--ks-key-alias','listenloop','--ks-pass','pass:listenloop-local','--key-pass','pass:listenloop-local','--out','downloads\ListenLoop-1.0.0.apk','build\aligned.apk')
Invoke-Checked "$JavaHome\bin\java.exe" @('-jar',"$bt\lib\apksigner.jar",'verify','--verbose','downloads\ListenLoop-1.0.0.apk')
Write-Output 'APK 已生成：downloads\ListenLoop-1.0.0.apk'

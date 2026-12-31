# Dot-source this file before building Gradle/NDK/CMake projects:
#   . D:\WineAndroid\scripts\env.ps1

$env:JAVA_HOME = 'C:\Users\Hieu\tools\jdk-17'
$env:ANDROID_HOME = 'C:\Users\Hieu\tools\android-sdk'
$env:ANDROID_SDK_ROOT = 'C:\Users\Hieu\tools\android-sdk'

$prepend = @(
    "$env:JAVA_HOME\bin",
    "$env:ANDROID_HOME\platform-tools",
    "$env:ANDROID_HOME\build-tools\35.0.0",
    "$env:ANDROID_HOME\cmdline-tools\latest\bin"
)
$current = $env:PATH -split ';'
foreach ($p in $prepend) {
    if ($current -notcontains $p) {
        $env:PATH = "$p;$env:PATH"
    }
}
Write-Host "Loaded env: JAVA_HOME=$env:JAVA_HOME | ANDROID_HOME=$env:ANDROID_HOME"

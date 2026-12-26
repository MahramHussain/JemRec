#Requires -Version 7.0

[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot

Push-Location -LiteralPath $repoRoot
try {
    $gradleArguments = @('assembleDebug', '--dependency-verification', 'strict', '--console=plain')
    if ($IsWindows) {
        $wrapper = '.\gradlew.bat'
        $gradleArguments += @(
            ':app:testDebugUnitTest',
            '--tests', '*.calls.VoipTest',
            '--tests', '*.calls.BotimCallNotesTest',
            '--tests', '*.calls.GoChatCallNotesTest',
            '--tests', '*.contract.PackageQueriesTest',
            '--tests', '*.contract.PreferencesInventoryTest',
            '--tests', '*.ui.SettingsFileTest.everyPreferenceTravelsOrStays',
            '--tests', '*.ui.SettingsImportTest.goChatAndAnExplicitDateOnlyChoiceTravelTogether',
            '--tests', '*.recordings.AppStorageTargetTest',
            '--tests', '*.recordings.RecordingSaverTest.aPhoneContactIsInTheFilenameByDefault',
            '--tests', '*.recordings.FileNamesTest',
            '--tests', '*.recordings.RecordingCallerOverridesTest',
            '--tests', '*.text.TranslationsTest',
            '--tests', '*.ui.screens.SettingsScreenshots.overview',
            '--tests', '*.ui.screens.SettingsScreenshots.messengerCallsBeforeAndroid14',
            '--tests', '*.ui.screens.SettingsScreenshots.messengerCallsNoneInstalled'
        )
    } else {
        $wrapper = './gradlew'
        $gradleArguments += @('test', ':daemon-tests:errorProne', 'lint')
    }
    & $wrapper @gradleArguments
    if ($LASTEXITCODE -ne 0) { throw "Gradle verification failed with exit code $LASTEXITCODE." }

    $apk = (Resolve-Path -LiteralPath 'app/build/outputs/apk/debug/app-debug.apk').Path
    $jar = (Resolve-Path -LiteralPath 'shellserver/jemrec-capture.jar').Path
    $jarHash = (Get-FileHash -LiteralPath $jar).Hash
    $jarArchive = [IO.Compression.ZipFile]::OpenRead($jar)
    try {
        if (-not $jarArchive.GetEntry('classes.dex')) {
            throw 'The capture JAR does not contain classes.dex.'
        }
    } finally {
        $jarArchive.Dispose()
    }

    $apkArchive = [IO.Compression.ZipFile]::OpenRead($apk)
    try {
        $entry = $apkArchive.GetEntry('assets/jemrec-capture.jar')
        if (-not $entry) { throw 'The APK does not contain the capture JAR.' }
        $stream = $entry.Open()
        try {
            if ((Get-FileHash -InputStream $stream).Hash -ne $jarHash) {
                throw 'The packaged capture JAR differs from the compiled JAR.'
            }
        } finally {
            $stream.Dispose()
        }
    } finally {
        $apkArchive.Dispose()
    }

    $apkHash = (Get-FileHash -LiteralPath $apk).Hash
    Write-Output "Verified build and packaged capture JAR SHA-256: $jarHash"
    Write-Output "APK SHA-256: $apkHash"
} finally {
    Pop-Location
}

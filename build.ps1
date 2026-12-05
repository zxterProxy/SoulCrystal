$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
try {
    $candidates = @($env:JAVA_HOME, 'C:\Program Files\Zulu\zulu-17')
    if (Get-Command javac -ErrorAction SilentlyContinue) {
        $candidates += (Split-Path (Split-Path (Get-Command javac).Source))
    }
    $jdk = $null
    foreach ($candidate in $candidates) {
        if (-not $candidate) { continue }
        $javac = Join-Path $candidate 'bin\javac.exe'
        if (-not (Test-Path $javac)) { continue }
        $v = (& $javac -version 2>&1 | Out-String)
        if ($v -match 'javac (17|18|19|20|21|22|23|24)(\.|\s|$)') { $jdk = $candidate; break }
    }
    if (-not $jdk) { throw 'Set JAVA_HOME to a valid JDK 17-24 (JDK 17 recommended).' }
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin;$env:Path"
    Write-Host "Using JDK: $jdk"
    $version = '8.14.3'
    $cache = Join-Path $PSScriptRoot '.gradle-bootstrap'
    $gradle = Join-Path $cache "gradle-$version\bin\gradle.bat"
    if (-not (Test-Path $gradle)) {
        New-Item -ItemType Directory -Force $cache | Out-Null
        $url = "https://services.gradle.org/distributions/gradle-$version-bin.zip"
        $zip = Join-Path $cache 'gradle.zip'
        $checksum = Join-Path $cache 'gradle.sha256'
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        Write-Host 'Downloading official Gradle checksum...'
        Invoke-WebRequest -UseBasicParsing -Uri "$url.sha256" -OutFile $checksum
        $expected = (Get-Content -LiteralPath $checksum -Raw).Trim()
        if ($expected -notmatch '^[0-9a-fA-F]{64}$') {
            throw 'Invalid Gradle checksum response.'
        }
        $valid = $false
        if (Test-Path -LiteralPath $zip) {
            $valid = (Get-FileHash -Algorithm SHA256 -LiteralPath $zip).Hash -eq $expected
        }
        if ($valid) {
            Write-Host 'Using previously downloaded Gradle archive (SHA256 verified).'
        } else {
            Write-Host 'Downloading official Gradle distribution...'
            Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
            if ((Get-FileHash -Algorithm SHA256 -LiteralPath $zip).Hash -ne $expected) {
                Remove-Item -LiteralPath $zip -Force
                throw 'Gradle distribution checksum mismatch.'
            }
        }
        Write-Host 'Extracting Gradle...'
        Expand-Archive -LiteralPath $zip -DestinationPath $cache -Force
        if (-not (Test-Path -LiteralPath $gradle)) { throw 'Gradle executable not found after extraction.' }
        Remove-Item -LiteralPath $zip -Force
    }
    & $gradle --no-daemon build
    exit $LASTEXITCODE
} catch {
    Write-Error $_ -ErrorAction Continue
    exit 1
}

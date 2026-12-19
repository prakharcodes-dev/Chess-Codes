$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

$javac = Get-Command javac -ErrorAction Stop
$java = Get-Command java -ErrorAction Stop
$classes = Join-Path $PSScriptRoot 'backend/target/classes'
$lib = Join-Path $PSScriptRoot 'backend/target/dependency'
New-Item -ItemType Directory -Force $classes, $lib | Out-Null
$jar = Join-Path $lib 'h2-2.4.240.jar'
$cache = Join-Path $HOME '.m2/repository/com/h2database/h2/2.4.240/h2-2.4.240.jar'
$expected = '29B70E427CC1C40CDC376283ADBB0CC62853073797BB5FE5761F81FE73D57CE0'

if (!(Test-Path -LiteralPath $jar)) {
    if (Test-Path -LiteralPath $cache) {
        Copy-Item -LiteralPath $cache -Destination $jar
    } else {
        Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/com/h2database/h2/2.4.240/h2-2.4.240.jar' -OutFile $jar
    }
}
if ((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -ne $expected) {
    throw 'H2 driver checksum mismatch. Remove the downloaded driver and try again.'
}
$sources = Get-ChildItem -LiteralPath 'backend/src' -Filter '*.java' | ForEach-Object FullName
& $javac.Source --release 17 -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
& $java.Source -cp "$classes;$lib/*" ChessServe

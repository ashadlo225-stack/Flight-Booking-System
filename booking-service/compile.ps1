$bat = Get-Content "C:\Flight-Booking-System\booking-service\run-booking.bat" -Raw
$regex = '-classpath "([^"]+)"'
if ($bat -match $regex) {
    $cp = $matches[1]
    $sources = Get-ChildItem -Path "C:\Flight-Booking-System\booking-service\src\main\java" -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName
    Write-Host "Compiling $($sources.Count) files..."
    & "C:\Program Files\Java\jdk-23\bin\javac.exe" -d "C:\Flight-Booking-System\booking-service\target\classes" -cp $cp $sources
    Write-Host "Javac ExitCode: $LASTEXITCODE"
} else {
    Write-Host "Classpath pattern not matched"
}

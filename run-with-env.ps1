# Loads .env into the current PowerShell session, then runs the given command.
# Usage:  .\run-with-env.ps1 mvn -pl auth-service spring-boot:run
Get-Content "$PSScriptRoot\.env" | Where-Object { $_ -match '^\s*[^#=\s]+=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2
    Set-Item -Path "Env:$($k.Trim())" -Value $v.Trim()
}
if ($args.Count -gt 0) { & $args[0] $args[1..($args.Count - 1)] }

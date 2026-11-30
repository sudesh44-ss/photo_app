$lines = [System.IO.File]::ReadAllLines('C:\Users\suryw\.gemini\antigravity\brain\03944cb3-66de-4467-9886-4e925637554f\.system_generated\logs\transcript_full.jsonl')
$entry = $lines[260] | ConvertFrom-Json
[System.IO.File]::WriteAllText('H:\photo_app\phase3_req.txt', $entry.content)
Write-Output "Successfully saved phase3_req.txt"

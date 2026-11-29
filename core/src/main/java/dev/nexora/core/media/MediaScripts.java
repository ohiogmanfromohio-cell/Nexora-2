package dev.nexora.core.media;

/**
 * The helper scripts, kept as readable source so anyone can check what runs. Both only read the
 * current track: nothing is changed, saved or sent anywhere.
 */
public final class MediaScripts {
    private MediaScripts() { }

    public static final String WINDOWS = join(
        "$ErrorActionPreference = 'Stop'",
        "try {",
        "  Add-Type -AssemblyName System.Runtime.WindowsRuntime",
        "  $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]",
        "  $trackType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]",
        "  $asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1",
        "  function Wait-Result($operation, $type) {",
        "    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))",
        "    if (-not $task.Wait(4000)) { throw 'timed out' }",
        "    $task.Result",
        "  }",
        "  $manager = Wait-Result ($managerType::RequestAsync()) $managerType",
        "  $game = (Get-CimInstance Win32_Process -Filter ('ProcessId=' + $PID)).ParentProcessId",
        "} catch {",
        "  [Console]::Out.WriteLine('error')",
        "  exit 1",
        "}",
        "function Encode($text) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$text)) }",
        "function Number($value) { ([double]$value).ToString([Globalization.CultureInfo]::InvariantCulture) }",
        "$failures = 0",
        "# Stops by itself if the game is gone.",
        "while (Get-Process -Id $game -ErrorAction SilentlyContinue) {",
        "  $line = 'none'",
        "  try {",
        "    $session = $manager.GetSessions() | Where-Object { $_.SourceAppUserModelId -like '*Spotify*' } | Select-Object -First 1",
        "    if ($session) {",
        "      $track = Wait-Result ($session.TryGetMediaPropertiesAsync()) $trackType",
        "      $state = [string]$session.GetPlaybackInfo().PlaybackStatus",
        "      $time = $session.GetTimelineProperties()",
        "      $position = $time.Position.TotalSeconds",
        "      $length = $time.EndTime.TotalSeconds",
        "      if ($state -eq 'Playing') {",
        "        $age = ([DateTimeOffset]::Now - $time.LastUpdatedTime).TotalSeconds",
        "        if ($age -gt 0 -and $age -lt $length) { $position += $age }",
        "      }",
        "      $line = @($state, (Number $position), (Number $length), (Encode $track.Title), (Encode $track.Artist)) -join [char]9",
        "    }",
        "    $failures = 0",
        "  } catch {",
        "    # One failure is normal while songs change; many in a row are not.",
        "    $failures++",
        "    if ($failures -ge 5) { $line = 'error' }",
        "  }",
        "  [Console]::Out.WriteLine($line)",
        "  [Console]::Out.Flush()",
        "  Start-Sleep -Milliseconds 1000",
        "}");

    public static final String MAC = join(
        "if application \"Spotify\" is not running then return \"none\"",
        "tell application \"Spotify\"",
        "  set theState to player state as text",
        "  if theState is \"stopped\" then return \"none\"",
        "  set theTrack to current track",
        "  return theState & tab & (player position as text) & tab & ((duration of theTrack) as text) & tab & (name of theTrack) & tab & (artist of theTrack)",
        "end tell");

    private static String join(String... lines) {
        StringBuilder b = new StringBuilder();
        for (String line : lines) b.append(line).append('\n');
        return b.toString();
    }
}

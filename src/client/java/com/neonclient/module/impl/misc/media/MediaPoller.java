package com.neonclient.module.impl.misc.media;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Reads what is playing from the operating system's media controls (the same place the media keys and the
 * lock-screen widget use), so every player that registers there works: Spotify, YouTube Music and SoundCloud in
 * a browser or an app, and others. Windows uses the system media transport controls through PowerShell,
 * Linux uses playerctl (MPRIS). Nothing is sent over the network and no account / token is needed.
 */
public final class MediaPoller {
    public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    public static final boolean LINUX = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");

    private static final String WIN_COMMON = String.join("\n",
            "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }",
            "[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]",
            "[void][Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime]",
            "$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]",
            "$propType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]",
            "$mgr = Await ($mgrType::RequestAsync()) $mgrType");

    private static final String WIN_POLL = WIN_COMMON + "\n" + String.join("\n",
            "while ($true) {",
            "  try {",
            "    foreach ($s in $mgr.GetSessions()) {",
            "      $p = Await ($s.TryGetMediaPropertiesAsync()) $propType",
            "      $st = $s.GetPlaybackInfo().PlaybackStatus.ToString()",
            "      $tl = $s.GetTimelineProperties()",
            "      $pos = [math]::Round($tl.Position.TotalSeconds, 1)",
            "      $dur = [math]::Round($tl.EndTime.TotalSeconds - $tl.StartTime.TotalSeconds, 1)",
            "      $art = ''",
            "      try {",
            "        if ($p.Thumbnail -ne $null) {",
            "          $sha = [System.Security.Cryptography.SHA1]::Create()",
            "          $hash = ([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($s.SourceAppUserModelId + '|' + $p.Title + '|' + $p.Artist))) -replace '-', '')",
            "          $file = Join-Path $env:TEMP ('neon_art_' + $hash + '.img')",
            "          if (-not (Test-Path $file)) {",
            "            $rs = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])",
            "            $net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($rs)",
            "            $fs = [System.IO.File]::Create($file)",
            "            $net.CopyTo($fs)",
            "            $fs.Dispose(); $net.Dispose(); $rs.Dispose()",
            "          }",
            "          if ((Get-Item $file).Length -gt 0) { $art = $file }",
            "        }",
            "      } catch { }",
            "      $t = ($p.Title -replace \"[`t`r`n]\", ' ')",
            "      $a = ($p.Artist -replace \"[`t`r`n]\", ' ')",
            "      Write-Output (($s.SourceAppUserModelId, $t, $a, $st, $pos, $dur, $art) -join \"`t\")",
            "    }",
            "  } catch { }",
            "  Write-Output '--'",
            "  [Console]::Out.Flush()",
            "  Start-Sleep -Milliseconds 1000",
            "}");

    private static final String WIN_CONTROL = WIN_COMMON + "\n" + String.join("\n",
            "$want = $env:NEON_MEDIA_APP",
            "foreach ($s in $mgr.GetSessions()) {",
            "  if ($s.SourceAppUserModelId -eq $want) {",
            "    $boolType = [bool]",
            "    switch ($env:NEON_MEDIA_ACTION) {",
            "      'toggle' { [void](Await ($s.TryTogglePlayPauseAsync()) $boolType) }",
            "      'next' { [void](Await ($s.TrySkipNextAsync()) $boolType) }",
            "      'previous' { [void](Await ($s.TrySkipPreviousAsync()) $boolType) }",
            "    }",
            "  }",
            "}");

    private volatile List<MediaSession> sessions = List.of();
    private volatile long sampledAt;
    private volatile boolean running;
    private Thread thread;
    private Process process;

    public List<MediaSession> sessions() {
        return sessions;
    }

    public long sampledAt() {
        return sampledAt;
    }

    public static boolean supported() {
        return WINDOWS || LINUX;
    }

    public synchronized void start() {
        if (running || !supported()) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "Neon-MediaPoller");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        if (process != null) {
            process.destroy();
            process = null;
        }
        if (thread != null) {
            thread.interrupt();
            thread = null;
        }
        sessions = List.of();
    }

    private void loop() {
        try {
            if (WINDOWS) {
                loopWindows();
            } else {
                loopLinux();
            }
        } catch (Exception ignored) {
            // media info is optional; just stop showing it
        } finally {
            running = false;
            sessions = List.of();
        }
    }

    private void loopWindows() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-EncodedCommand", java.util.Base64.getEncoder().encodeToString(WIN_POLL.getBytes(StandardCharsets.UTF_16LE)));
        pb.redirectErrorStream(true);
        Process p = pb.start();
        synchronized (this) {
            process = p;
        }
        List<MediaSession> batch = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = r.readLine()) != null) {
                if (line.equals("--")) {
                    sessions = List.copyOf(batch);
                    sampledAt = System.currentTimeMillis();
                    batch.clear();
                    continue;
                }
                String[] f = line.split("\t", -1);
                if (f.length >= 6) {
                    batch.add(new MediaSession(f[0], f[1], f[2], f[3].equalsIgnoreCase("Playing"), num(f[4]), num(f[5]),
                            f.length >= 7 ? f[6] : ""));
                }
            }
        } finally {
            p.destroy();
        }
    }

    private void loopLinux() throws Exception {
        while (running) {
            try {
                ProcessBuilder pb = new ProcessBuilder("playerctl", "-a", "metadata", "--format",
                        "{{playerName}}\t{{title}}\t{{artist}}\t{{status}}\t{{position}}\t{{mpris:length}}\t{{mpris:artUrl}}");
                pb.redirectErrorStream(true);
                Process p = pb.start();
                List<MediaSession> batch = new ArrayList<>();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String[] f = line.split("\t", -1);
                        if (f.length >= 6) {
                            batch.add(new MediaSession(f[0], f[1], f[2], f[3].equalsIgnoreCase("Playing"),
                                    num(f[4]) / 1_000_000.0, num(f[5]) / 1_000_000.0,
                                    f.length >= 7 ? localArt(f[6]) : ""));
                        }
                    }
                }
                p.waitFor(2, TimeUnit.SECONDS);
                sessions = List.copyOf(batch);
                sampledAt = System.currentTimeMillis();
            } catch (java.io.IOException missing) {
                sessions = List.of(); // playerctl not installed
            }
            Thread.sleep(1000);
        }
    }

    /** Cover art from playerctl: a file:// path is used directly, an http(s) link is downloaded once and cached. */
    private static String localArt(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        try {
            if (url.startsWith("file://")) {
                return java.nio.file.Path.of(java.net.URI.create(url)).toString();
            }
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                return "";
            }
            java.nio.file.Path file = java.nio.file.Path.of(System.getProperty("java.io.tmpdir"),
                    "neon_art_" + Integer.toHexString(url.hashCode()) + ".img");
            if (!java.nio.file.Files.exists(file)) {
                java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                        .connectTimeout(java.time.Duration.ofSeconds(5))
                        .followRedirects(java.net.http.HttpClient.Redirect.NORMAL).build();
                java.net.http.HttpResponse<byte[]> res = client.send(
                        java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(8)).build(),
                        java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() != 200 || res.body().length == 0 || res.body().length > 4_000_000) {
                    return "";
                }
                java.nio.file.Files.write(file, res.body());
            }
            return file.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static double num(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /** Sends play/pause, next or previous to one session. {@code action} is toggle, next or previous. */
    public static void control(String app, String action) {
        if (!supported() || app == null || !(action.equals("toggle") || action.equals("next") || action.equals("previous"))) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                ProcessBuilder pb;
                if (WINDOWS) {
                    pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                            "-EncodedCommand", java.util.Base64.getEncoder().encodeToString(WIN_CONTROL.getBytes(StandardCharsets.UTF_16LE)));
                    pb.environment().put("NEON_MEDIA_APP", app);
                    pb.environment().put("NEON_MEDIA_ACTION", action);
                } else {
                    String cmd = action.equals("toggle") ? "play-pause" : action;
                    pb = new ProcessBuilder("playerctl", "-p", app, cmd);
                }
                pb.redirectErrorStream(true);
                Process p = pb.start();
                p.getInputStream().readAllBytes();
                p.waitFor(10, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // no media player to control
            }
        }, "Neon-MediaControl");
        t.setDaemon(true);
        t.start();
    }
}

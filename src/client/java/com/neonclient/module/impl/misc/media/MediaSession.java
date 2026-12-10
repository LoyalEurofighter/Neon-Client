package com.neonclient.module.impl.misc.media;

/** One player the operating system knows about (Spotify, a browser tab playing YouTube Music / SoundCloud ...). */
public record MediaSession(String app, String title, String artist, boolean playing, double positionSec, double durationSec, String artPath) {
    public String source() {
        String a = app == null ? "" : app.toLowerCase();
        if (a.contains("spotify")) return "Spotify";
        if (a.contains("music.youtube") || a.contains("youtubemusic") || a.contains("youtube-music") || a.contains("ytmusic")) return "YouTube Music";
        if (a.contains("soundcloud")) return "SoundCloud";
        if (a.contains("chrome")) return "Chrome";
        if (a.contains("msedge") || a.contains("edge")) return "Edge";
        if (a.contains("firefox")) return "Firefox";
        if (a.contains("brave")) return "Brave";
        if (a.contains("opera")) return "Opera";
        if (a.contains("vlc")) return "VLC";
        return app == null || app.isBlank() ? "Media" : app.replaceAll("\\.exe$", "");
    }

    public int accent() {
        return switch (source()) {
            case "Spotify" -> 0xFF1DB954;
            case "YouTube Music" -> 0xFFFF0033;
            case "SoundCloud" -> 0xFFFF5500;
            default -> 0xFF6AA6FF;
        };
    }
}

# Shqip TV Lite
Separate native Android TV player. It uses category-first Xtream loading, an M3U parser, in-memory bounded catalog caching, native recycled list rows, no preview or channel logos, and one Media3 player for playback. Home is available before loading remote data. The user supplies their own playlist; nothing is bundled.

Test beta: a debug-signed APK is produced by GitHub Actions. Do not treat this as production-signed or benchmarked. M3U entries are shown under Live TV; programme guide requires Xtream provider support. The first large M3U import and playback remain dependent on provider speed. Single active playlist, separate app data from the older app.

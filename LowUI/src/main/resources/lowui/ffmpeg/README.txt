OPTIONAL: drop ffmpeg.exe (Windows) or ffmpeg (Linux/macOS) into THIS folder BEFORE building
and it gets bundled inside the jar. On first launch LowUI copies it to .minecraft/lowui/ffmpeg/.

Notes:
 - GitHub rejects single files over 100 MB. The full "essentials" ffmpeg.exe is close to that.
   Use a slim/"lgpl-shared-minimal" build, or skip bundling and just put ffmpeg.exe into
   .minecraft/lowui/ffmpeg/ yourself.
 - Mind FFmpeg's license (LGPL/GPL) if you publish a jar that contains it.

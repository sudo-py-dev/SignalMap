# SignalMap showcase video

`SignalMap-showcase-he.mp4`: a 50-second, 1080p Hebrew showcase with a Hebrew voiceover.

The video is an animated recreation of the app's UI, built in HTML and recorded frame by frame. It is not a screen recording. It uses the app's real Hebrew strings, colors and icons.

## Rebuild

From `source/`:

1. `npm install`, which installs the fonts and Material icons.
2. Narration: `pip install "blue-onnx[hebrew]"`, download `notmax123/BlueV3-onnx` from Hugging Face into `models/bluev3`, then run `python vo.py noa`. The narration text is in `lines.json`.
3. Frames: `node render_he.js silent_he.mp4 30` (needs Playwright and ffmpeg). `warp.json` stretches each scene to fit its narration line.
4. Mix the narration clips at the scene start times and mux them with ffmpeg.

`index.html` is the English layout, without narration.

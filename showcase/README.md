# SignalMap showcase video

`SignalMap-showcase-he.mp4`: a 63-second, 1080p Hebrew showcase with a male Hebrew voiceover (BlueTTS voice "david").

The video is an animated recreation of the app's UI, built in HTML and recorded frame by frame. It is not a screen recording. It uses the app's real Hebrew strings, colors and icons.

## Rebuild

From `source/`:

1. `npm install`, which installs the fonts and Material icons.
2. Narration: `pip install "blue-onnx[hebrew]"`, download `notmax123/BlueV3-onnx` from Hugging Face into `models/bluev3`, then run `python vo.py david`. The narration text is in `lines.json`.
3. Frames: `node render_he.js silent_he.mp4 30` (needs Playwright and ffmpeg). `warp.json` stretches each scene to fit its narration line.
4. Music: `python music.py` synthesizes the original background track (`music.wav`).
5. Mix the narration clips at the scene start times, lay the music under them (ducked with ffmpeg `sidechaincompress`) and mux with the video.

`index.html` is the English layout, without narration.

import soundfile as sf, json, sys, numpy as np
from blue_onnx import BlueTTS
voice=sys.argv[1]
L=json.load(open("lines.json"))
tts=BlueTTS(onnx_dir="models/bluev3/onnx", style_json=f"models/bluev3/voices/{voice}.json")
out={}
for k,txt in L.items():
    s,sr=tts.synthesize(txt, lang="he"); s=np.asarray(s,dtype=np.float32)
    # trim silence
    a=np.where(np.abs(s)>0.01)[0]; s=s[max(0,a[0]-800):a[-1]+2000]
    sf.write(f"vo/{voice}_{k}.wav",s,sr); out[k]=round(len(s)/sr,2)
print(json.dumps(out))

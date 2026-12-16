import numpy as np, soundfile as sf
SR=48000; DUR=63.28; BPM=96; beat=60/BPM; bar=4*beat
N=int(SR*DUR); t=np.arange(N)/SR
L=np.zeros(N); Rr=np.zeros(N)
mid=lambda m:440*2**((m-69)/12)
prog=[[48,55,60,64,67],[43,50,59,62,67],[45,52,57,60,64],[41,48,57,60,65]]  # C G Am F
def add(sig,start,pan=0.0,gain=1.0):
    i=int(start*SR); j=min(N,i+len(sig))
    if i>=N: return
    s=sig[:j-i]*gain; L[i:j]+=s*(1-pan)/1.0*0.5+s*0.5*(1-abs(pan)); Rr[i:j]+=s*(1+pan)*0.5+s*0.5*(1-abs(pan))
def env(n,a,d):
    tt=np.arange(n)/SR; return np.minimum(1,tt/a)*np.exp(-tt/d)
def pad(f,dur):
    n=int(dur*SR); tt=np.arange(n)/SR
    w=sum(np.sin(2*np.pi*f*k*tt*(1+0.0015*(k%2)))/k**1.6 for k in range(1,6))
    a=np.minimum(1,tt/0.9)*np.minimum(1,(dur-tt)/0.9); return w*a
def pluck(f,dur=1.2):
    n=int(dur*SR); tt=np.arange(n)/SR
    w=np.sin(2*np.pi*f*tt)+0.35*np.sin(2*np.pi*2*f*tt)*np.exp(-tt*6)+0.12*np.sin(2*np.pi*3*f*tt)*np.exp(-tt*9)
    return w*env(n,0.004,0.35)
def bass(f,dur):
    n=int(dur*SR); tt=np.arange(n)/SR
    return (np.sin(2*np.pi*f*tt)+0.2*np.sin(2*np.pi*2*f*tt))*env(n,0.01,0.9)
def kick():
    n=int(0.35*SR); tt=np.arange(n)/SR; f=48+90*np.exp(-tt*30)
    return np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-tt*9)
rng=np.random.default_rng(3)
def hat():
    n=int(0.06*SR); x=rng.standard_normal(n); x=np.diff(np.concatenate([[0],x]))
    return x*np.exp(-np.arange(n)/SR*70)
nb=int(np.ceil(DUR/bar))
pattern=[0,2,4,3,1,2,4,2]  # arp indices into chord (upper voices)
for b in range(nb):
    ch=prog[b%4]; t0=b*bar
    for m in ch[1:]: add(pad(mid(m),bar+0.6),t0,pan=0.0,gain=0.045)
    if b>=1:
        for k in range(8):
            m=ch[pattern[k]]+12
            add(pluck(mid(m)),t0+k*beat/2,pan=(-0.35 if k%2 else 0.35),gain=0.10*(1.0 if k%2==0 else 0.75))
    add(bass(mid(ch[0]-12),beat*2),t0,gain=0.16); add(bass(mid(ch[0]-12),beat*2),t0+2*beat,gain=0.12)
    if 2<=b<nb-2:
        for k in range(4):
            add(kick(),t0+k*beat,gain=0.20 if k%2==0 else 0.12)
            add(hat(),t0+k*beat+beat/2,pan=0.3,gain=0.05)
# final chord
add(pad(mid(60),4)+pad(mid(64),4)+pad(mid(67),4),DUR-4.2,gain=0.05)
x=np.stack([L,Rr],1)
# simple reverb: decaying noise impulse response
ir_n=int(1.6*SR); ir=rng.standard_normal(ir_n)*np.exp(-np.arange(ir_n)/SR*3.2); ir/=np.sqrt((ir**2).sum())
from numpy.fft import rfft,irfft
M=1<<int(np.ceil(np.log2(N+ir_n)))
wet=np.stack([irfft(rfft(x[:,c],M)*rfft(ir,M),M)[:N] for c in range(2)],1)
y=x*0.8+wet*0.35
fade=np.minimum(1,t/2.0)*np.minimum(1,(DUR-t)/3.0); y*=fade[:,None]
y/=np.abs(y).max()*1.12
sf.write("music.wav",y.astype(np.float32),SR)
print("ok",y.shape[0]/SR)

const {chromium}=require('playwright');const {spawn}=require('child_process');
(async()=>{const fps=+process.argv[3]||30,out=process.argv[2];
const b=await chromium.launch();const pg=await b.newPage({viewport:{width:1920,height:1080}});
pg.on('pageerror',e=>console.log('ERR',e.message));
await pg.goto('file://'+__dirname+'/index_he.html?warp='+encodeURIComponent(require('fs').readFileSync(__dirname+'/warp.json','utf8').trim()));await pg.evaluate(()=>document.fonts.ready);
const T=await pg.evaluate(()=>VIDEO_END);const N=Math.round(T*fps);
const ff=spawn('ffmpeg',['-y','-loglevel','error','-f','image2pipe','-framerate',String(fps),'-c:v','png','-i','-',
 '-c:v','libx264','-preset','slow','-crf','16','-pix_fmt','yuv420p','-movflags','+faststart',out],{stdio:['pipe','inherit','inherit']});
const t0=Date.now();
for(let i=0;i<N;i++){await pg.evaluate(t=>render(t),i/fps);const buf=await pg.screenshot({type:'png'});
 if(!ff.stdin.write(buf))await new Promise(r=>ff.stdin.once('drain',r));
 if(i%150===0)console.log(i,'/',N,((Date.now()-t0)/1000).toFixed(0)+'s');}
ff.stdin.end();await new Promise(r=>ff.on('close',r));await b.close();console.log('done',N)})();

(()=>{
if(window.studioUI)return;
const native=window.MiaopuStudio;
const style=document.createElement('style');
style.textContent=`
#film{background:var(--deep);color:white;gap:6px;padding:0 16px;width:auto;font-size:16px}
#film svg{width:23px;height:23px}
@media(max-width:760px){#film{width:var(--button);padding:0}#film span{display:none}}
@media(max-width:455px){.brand{font-size:0;gap:0}nav{gap:5px}.counter{padding:0 9px}}
@media(max-width:365px){header .brand{display:none}header nav{width:100%;justify-content:space-between}}
#studio{position:fixed;inset:0;z-index:100;display:flex;align-items:center;justify-content:center;background:#1b302d91;padding:12px}
#studio article{background:#fffaf1;color:#332a24;border-radius:26px;padding:clamp(16px,3.2vmin,32px);width:min(95vw,760px);max-height:96vh;overflow:auto;touch-action:pan-y;box-shadow:0 16px 70px #091e2244}
#studio *{touch-action:pan-y}
#studio h2{font-size:clamp(21px,3.8vmin,32px);margin:0;letter-spacing:.04em}
#studio p{font-size:clamp(14px,2.2vmin,18px);color:#796557;line-height:1.6;margin:10px 0}
#studio .studioTop{display:flex;align-items:center;justify-content:space-between;margin-bottom:16px}
#studio button{border-radius:28px;background:#eee8dc;padding:12px 18px;font-size:16px;min-height:46px}
#studio button.main{background:#174e46;color:white}
#studio button:disabled{opacity:.48}
#studio .studioTop button{padding:0;min-height:38px;width:38px;font-size:26px}
#studio section{display:flex;align-items:center;gap:22px}
#studio .ctrl{flex:1;display:grid;gap:10px}
#studio small{font-size:13px;color:#806b57;line-height:1.5}
#studio .display{background:#102925;width:51%;height:min(54vh,370px);display:flex;align-items:center;justify-content:center;border-radius:16px;color:#fff;overflow:hidden}
#studio canvas{display:block;max-width:100%;max-height:100%;object-fit:contain}
#studio .modes{display:flex;flex-wrap:wrap;gap:6px}
 #studio .modes button{font-size:15px;padding:9px 10px;flex:auto}
#studio button.picked{box-shadow:inset 0 0 0 2px var(--deep);color:var(--deep);background:#e3f0e6}
#studio .remove{background:none;padding:4px;color:#a94333;min-height:32px;font-size:14px}
#studio .saved{display:flex;align-items:center;gap:14px;justify-content:space-between;border-top:1px solid #ddd3c5;margin-top:18px;padding-top:14px}
#studio #saveNote{font-weight:600;color:#174e46;font-size:15px;line-height:1.4}
#studio progress{width:100%;accent-color:#174e46}
#recTime{position:fixed;z-index:30;left:16px;top:16px;border-radius:24px;background:#132622bb;color:white;padding:7px 13px;pointer-events:none;font:600 14px sans-serif;font-variant-numeric:tabular-nums}
#recTime:before{content:'';display:inline-block;border-radius:50%;background:#ff6454;width:10px;height:10px;margin-right:7px}
@media(orientation:portrait){#studio section{flex-direction:column;gap:12px}#studio .ctrl{width:100%}#studio .display{width:100%;height:min(40vh,420px)}}
@media(max-height:480px){#studio .studioTop{margin-bottom:6px}#studio .ctrl{gap:6px}#studio p{margin:0}#studio button{min-height:35px;padding:7px 12px}#studio .display{height:62vh}#studio article{padding:10px}#studio section{gap:10px}#studio .display{width:45%}#studio .ctrl{gap:4px}#studio .modes button{font-size:13px;padding:7px 5px}#studio small{font-size:12px}}
`;
document.head.appendChild(style);
const btn=document.createElement('button');
btn.id='film';btn.className='round';btn.setAttribute('aria-label','拍摄');
btn.innerHTML='<svg viewBox="0 0 24 24"><rect x="2" y="5" width="13" height="14" rx="3"/><path d="M15 10l6-4v12l-6-4z"/></svg><span>拍摄</span>';
$('records').before(btn);
const overlay=document.createElement('div'),badge=document.createElement('div');
overlay.id='studio';badge.id='recTime';badge.hidden=overlay.hidden=true;document.body.append(overlay,badge);
let page='',mode=0,loaded=null,timer,tap,started,exporting=false,record=false;
function screen(key,title,html){
 page=key;overlay.hidden=false;
 overlay.innerHTML='<article><div class="studioTop"><h2>'+title+'</h2><button id="sClose" aria-label="关闭">×</button></div>'+html+'</article>';
 $('sClose').onclick=close;
}
function close(){
 if(exporting)return;
 if(page==='view'||page==='request')native.stop();
 overlay.hidden=true;page='';loaded=null;
}
function info(warning){
 const old=native.hasClip();
 screen('intro','猫咪摄影师',`
 <p>把平板放上支架，让前置摄像头朝向猫咪。先预览，再开始追逐。</p>
 <p>只录前摄和游戏画面，保留开启的游戏音效，不录麦克风。返回玩具屋或切到后台即停止，最长 5 分钟。</p>
 <p><b>只在本机保留最近一段原片。${old?'新录像会替换上次原片，请先导出想留的版本。':'录一次，可导出三种画面。'}</b></p>
 ${warning?'<p style="color:#a94333">未获相机权限。可在系统设置中允许相机，普通追逐不受影响。</p>':''}
 <button class="main" id="camera">打开前摄预览</button>
 ${old?'<div class="saved">上次的录像<button id="review">选择模板并导出</button></div>':''}`);
 $('camera').onclick=()=>{page='request';native.request()};
 if(old)$('review').onclick=edit;
}
btn.onclick=()=>info(false);
function viewfinder(){
 screen('view','调整取景',`<section><div class="display" id="windowCam">正在连接前摄…</div>
 <div class="ctrl"><p>调节支架倾角，让脸和前爪都在画面里。录制时保持当前方向。</p>
 <div class="modes"><button id="flipCam">镜像已开</button><button id="rotateCam">旋转 90°</button></div>
 <button id="roll" class="main" disabled>开始录制并追逐</button>
 <small>长按右上角暂停键 1 秒结束录制。</small></div></section>`);
 let mirror=true;
 $('rotateCam').disabled=$('flipCam').disabled=true;
 $('rotateCam').onclick=()=>native.rotate();
 $('flipCam').onclick=()=>{mirror=!mirror;native.flip(mirror);$('flipCam').textContent=mirror?'镜像已开':'镜像已关'};
 $('roll').onclick=()=>{$('roll').disabled=true;$('rotateCam').disabled=$('flipCam').disabled=true;native.start()};
 requestAnimationFrame(()=>requestAnimationFrame(()=>{
  if(page!=='view')return;
  const r=$('windowCam').getBoundingClientRect();
  native.mount(r.left/innerWidth,r.top/innerHeight,r.width/innerWidth,r.height/innerHeight);
 }));
}
function connectAudio(){
 if(!audio||!master||!opt.sound)return;
 try{
  tap=audio.createScriptProcessor(4096,2,1);
  tap.onaudioprocess=e=>{
   if(!record)return;
   const input=e.inputBuffer,L=input.getChannelData(0),R=input.getChannelData(1);
   const out=new Int16Array(Math.round(input.duration*24000));
   for(let i=0;i<out.length;i++){
    const j=Math.floor(i*input.length/out.length);
    out[i]=Math.max(-32767,Math.min(32767,(L[j]+R[j])*16383));
   }
   native.audio(btoa(String.fromCharCode.apply(null,new Uint8Array(out.buffer))),Math.max(0,(performance.now()-started)/1000-input.duration));
  };
  master.connect(tap);tap.connect(audio.destination);
 }catch(e){console.warn('Game audio',e)}
}
function disconnect(){
 clearInterval(timer);record=false;badge.hidden=true;
 if(tap){try{master.disconnect(tap);tap.disconnect()}catch(e){} tap.onaudioprocess=null;tap=null;}
}
function begin(){
 if(page!=='view'){native.stop();return}
 page='';overlay.hidden=true;record=true;$('go').click();badge.textContent='00:00';badge.hidden=false;
 started=performance.now();connectAudio();
 timer=setInterval(()=>{
   const s=Math.floor((performance.now()-started)/1000);
   badge.textContent=String(Math.floor(s/60)).padStart(2,'0')+':'+String(s%60).padStart(2,'0');
 },500);
 requestAnimationFrame(()=>requestAnimationFrame(()=>{if(record)native.arm()}));
}
const originalHome=home;
home=function(){
 if(record){disconnect();native.stop()}
 originalHome();
};
const back=window.backGame;
window.backGame=()=>{if(page){close();return true}return back()};
function edit(){
 mode=0;loaded=null;
 screen('edit','导出录像',`<section><div class="display"><canvas id="sample" width="1" height="1"></canvas></div>
 <div class="ctrl"><small id="duration">本机原片 · 画面示意</small>
 <div class="modes"><button class="picked">上下分屏</button><button>画中画</button><button>纯猫咪</button></div>
 <small id="layoutLabel">竖屏 9:16 · 上方猫咪，下方游戏</small>
 <div id="saveNote"></div>
 <progress hidden max="100" id="bar"></progress>
 <div class="modes"><button id="render" class="main">导出 MP4</button><button id="watch" hidden>播放成片</button></div>
 <button id="deleteClip" class="remove">删除本机原片</button></div></section>`);
 overlay.querySelectorAll('.modes button').forEach((b,i)=>b.onclick=()=>{
   mode=i;overlay.querySelector('.picked').classList.remove('picked');b.classList.add('picked');
   $('layoutLabel').textContent=['竖屏 9:16 · 上方猫咪，下方游戏','游戏全景 · 猫咪在左上角','只看前摄 · 保留游戏音效设置'][mode];
   $('watch').hidden=true;$('saveNote').textContent='';$('deleteClip').textContent='删除本机原片';draw();
 });
 $('deleteClip').onclick=()=>{
   if($('deleteClip').textContent==='确认删除原片？')native.erase();
   else $('deleteClip').textContent='确认删除原片？';
 };
 $('watch').onclick=()=>native.play();
 $('render').onclick=()=>{
   if(exporting){native.cancelExport();return}
   exporting=true;$('watch').hidden=true;
   overlay.querySelectorAll('button:not(#render)').forEach(b=>b.disabled=true);
   $('render').textContent='取消导出';$('bar').hidden=false;progress(0);native.save(mode);
 };
 native.poster();
}
function poster(data,x,y,ms){
 if(page!=='edit')return;
 $('duration').textContent='原片 '+Math.max(1,Math.round(ms/1000))+' 秒 · 画面示意';
 const image=new Image();
 image.onload=()=>{if(page==='edit'){loaded={image,x,y};draw()}};
 image.src='data:image/jpeg;base64,'+data;
}
function draw(){
 if(!loaded||page!=='edit')return;
 const {image,x,y}=loaded,c=$('sample'),ctx=c.getContext('2d'),w=image.width,h=image.height;
 const cam=[0,0,x,y],g=x===w?[0,y,w,h-y]:[x,0,w-x,h];
 c.width=[720,g[2],x][mode];c.height=[1280,g[3],y][mode];
 function place(src,left,top,width,height){
   const f=Math.min(width/src[2],height/src[3]),a=f*src[2],b=f*src[3];
   ctx.drawImage(image,...src,left+(width-a)/2,top+(height-b)/2,a,b);
 }
 if(!mode){
  const mid=1280*(y/x)/(y/x+g[3]/g[2]);
  const swatch=document.createElement('canvas');swatch.width=6;swatch.height=10;
  swatch.getContext('2d').drawImage(image,0,0,w>h?x:w,w>h?y:h,0,0,6,10);
  ctx.fillStyle='#102925';ctx.fillRect(0,0,720,1280);
  ctx.globalAlpha=.45;ctx.drawImage(swatch,0,0,720,1280);ctx.globalAlpha=1;
  const a=Math.min(mid-2,720*y/x),b=Math.min(1278-mid,720*g[3]/g[2]),start=(1276-a-b)/2;
  place(cam,0,start,720,a);place(g,0,start+a+4,720,b);
 }else if(mode===1){
  place(g,0,0,c.width,c.height);const f=Math.min(.3*c.width/x,.42*c.height/y);
  ctx.fillStyle='#fff9e6';ctx.fillRect(13,13,x*f+6,y*f+6);place(cam,16,16,x*f,y*f);
 }else place(cam,0,0,x,y);
}
function progress(p){if(page==='edit'){$('bar').value=p;$('saveNote').textContent='正在导出 '+p+'%'}}
function done(note,ok){
 exporting=false;if(page!=='edit')return;
 overlay.querySelectorAll('button').forEach(b=>b.disabled=false);
 $('watch').hidden=!ok;$('render').textContent='导出 MP4';$('bar').hidden=true;$('saveNote').textContent=note+(ok?'，可继续导出其他模板。':'');
}
window.studioUI={close,denied:()=>info(true),viewfinder,ready:()=>{if(page==='view')$('roll').disabled=$('rotateCam').disabled=$('flipCam').disabled=false},begin,
 ended:good=>{if(record)home();disconnect();overlay.hidden=true;page='';if(good)edit()},poster,progress,done};
})();

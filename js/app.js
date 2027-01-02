(function(){
  var root=document.documentElement,$=function(s,o){return (o||document).querySelector(s)},all=function(s,o){return [].slice.call((o||document).querySelectorAll(s))};
  var keep=function(k,v){try{localStorage.setItem(k,v)}catch(e){}};
  var en=root.lang==='en';

  // Tiếng Việt nằm trong trang, bản dịch ở js/en.js: khóa là đúng đoạn HTML tiếng Việt. Sửa chữ thì sửa cả khóa bên đó.
  if(en){
    document.title=EN['@title'];$('meta[name=description]').content=EN['@desc'];
    all('.t,main li>span,h1,h2,h3,h4,main p,li,.btn,summary,dt,dd,label,figcaption,.body,footer p,nav a').forEach(function(e){
      var k=e.innerHTML.replace(/\s+/g,' ').trim();if(EN[k])e.innerHTML=EN[k];
    });
  }
  $('#lang').textContent=en?'Tiếng Việt':'English';$('#lang').lang=en?'vi':'en';
  $('#lang').onclick=function(){
    keep('hue-lang',en?'vi':'en');
    location.href=location.pathname+(en?'?lang=vi':'?lang=en')+location.hash;
  };

  // Bấm một tính năng thì màn hình xe đổi sang trang đó.
  var tabs=all('.pages button'),cur=tabs[0],turn=0,screen=$('#screen');
  // Ảnh chỉ chụp tiếng Việt (anh Thuật chọn 02/01/2027), bản tiếng Anh dùng chung ảnh.
  var file=function(n){return 'man/vi-'+root.dataset.theme+'-'+n+'.webp?v=216'};
  // Mỗi tính năng có vài ảnh (trang và phần kéo xuống); pic là ảnh đang xem của tính năng cur.
  var pics=function(t){return t.dataset.anh.split(' ')},pic=0;
  function put(src){ // đợi ảnh giải mã xong mới thay, khỏi chớp trắng
    var n=new Image(),mine=++turn,done=function(){if(mine===turn)screen.src=src};
    n.src=src;n.decode().then(done,done);
  }
  function show(t){
    if(cur!==t)pic=0;cur=t;put(file(pics(t)[pic]));screen.alt=(en?'HUE-EX2 screen: ':'Màn hình HUE-EX2: ')+t.textContent;
    tabs.forEach(function(b){b.setAttribute('aria-selected',b===t);b.tabIndex=b===t?0:-1;$('#'+b.getAttribute('aria-controls')).hidden=b!==t});
  }
  tabs.forEach(function(b){b.onclick=function(){show(b)};b.onpointerenter=function(){new Image().src=file(pics(b)[0])}});
  $('.pages').onkeydown=function(e){
    var d={ArrowRight:1,ArrowLeft:-1}[e.key];if(!d)return;
    show(tabs[(tabs.indexOf(cur)+d+tabs.length)%tabs.length]);cur.focus();e.preventDefault();
  };

  function theme(t){
    root.dataset.theme=t;
    $('#theme').textContent=t==='toi'?(en?'Light theme':'Giao diện sáng'):(en?'Dark theme':'Giao diện tối');
    all('img[data-man]').forEach(function(i){i.src=file(i.dataset.man)});
    show(cur);
  }
  // Mũi tên trên khung xe: ảnh lớn thì đổi sang tính năng trước, sau; khung ver 2 thì lật qua các trang.
  all('.car .nav').forEach(function(b){
    var d=b.classList.contains('next')?1:-1,box=b.closest('.car');
    b.onclick=function(e){
      e.stopPropagation();
      // Khung lớn: lật qua các ảnh của tính năng đang chọn, hết thì sang tính năng kế.
      if(!box.classList.contains('roll')){
        var p=pics(cur);
        if(pic+d>=0&&pic+d<p.length){pic+=d;show(cur);return}
        var t=tabs[(tabs.indexOf(cur)+d+tabs.length)%tabs.length];show(t);pic=d>0?0:pics(t).length-1;show(t);return;
      }
      var i=$('img',box),list=tabs.map(function(t){return pics(t)[0]}),k=list.indexOf(i.dataset.man);
      i.dataset.man=list[(k+d+list.length)%list.length];i.src=file(i.dataset.man);
    };
  });
  $('#theme').onclick=function(){var t=root.dataset.theme==='toi'?'sang':'toi';keep('hue-nen',t);theme(t)};
  theme(root.dataset.theme);

  // Video TikTok chỉ tải khi người xem bấm, để trang nhẹ và TikTok không theo dõi ai chỉ mở trang.
  $('.tiktok').onclick=function(e){
    e.preventDefault();
    var f=document.createElement('iframe');f.className='tiktok';f.title='TikTok';f.allow='autoplay; fullscreen; encrypted-media';f.allowFullscreen=true;
    f.src='https://www.tiktok.com/player/v1/7724938901244120321?autoplay=1&rel=0';this.replaceWith(f);
  };

  // Mã menu ẩn: #* + (tháng + 10 hoặc + 5) + ngày + giờ kiểu 12 giờ.
  var ct=$('#carTime'),two=function(n){return (n<10?'0':'')+n};
  function code(add){var m=/^\d+-(\d+)-(\d+)T(\d+)/.exec(ct.value);return m?'#*'+two(+m[1]+add)+m[2]+two(+m[3]%12||12):'–'}
  function codes(){$('#codeEng').textContent=code(10);$('#codeDial').textContent=code(5)}
  var now=new Date();ct.value=now.getFullYear()+'-'+two(now.getMonth()+1)+'-'+two(now.getDate())+'T'+two(now.getHours())+':'+two(now.getMinutes());
  ct.oninput=codes;codes();
  all('a[href="#tim-ip"]').forEach(function(a){a.onclick=function(){$('#tim-ip').open=true}});

  // Xem ảnh lớn: bấm ảnh để mở, bấm lại hoặc Esc để đóng.
  var big=$('dialog'),im=$('img',big),from=null;
  function zoom(i,cls){from=i.closest('.car');big.classList.toggle('one',!from);im.src=i.src;im.alt=i.alt;im.className=cls;big.showModal()}
  all('.step img').forEach(function(i){i.onclick=function(){zoom(i,'')}});
  all('.car img').forEach(function(i){i.onclick=function(){zoom(i,'screen')}});
  // Mũi tên trong ảnh lớn bấm hộ mũi tên của khung xe rồi hiện ảnh mới.
  all('.nav',big).forEach(function(b){b.onclick=function(e){
    e.stopPropagation();if(!from)return;
    $(b.classList.contains('next')?'.next':'.prev',from).click();
    var i=$('img',from);im.src=from.classList.contains('roll')?i.src:file(pics(cur)[pic]);im.alt=i.alt;
  }});
  big.onclick=function(){big.close()};
  big.onkeydown=function(e){var d={ArrowRight:'.next',ArrowLeft:'.prev'}[e.key];if(d&&from)$(d,big).click()};

  // Lăn chuột: trang trôi theo rồi dừng từ từ. Bàn rê, điện thoại vốn đã mượt nên để nguyên.
  if(!matchMedia('(prefers-reduced-motion:reduce)').matches){
    var at=0,to=0,run=0,last=0;
    var stop=function(){cancelAnimationFrame(run);run=0};
    var step=function(t){
      at+=(to-at)*(1-Math.exp(-Math.max(0,t-last)/120));last=t;
      var end=Math.abs(to-at)<.5;if(end)at=to;
      scrollTo({top:at,behavior:'instant'});
      run=end?0:requestAnimationFrame(step);
    };
    addEventListener('wheel',function(e){
      if(e.ctrlKey||e.shiftKey||big.open||!e.deltaY||!e.wheelDeltaY||e.wheelDeltaY%120)return;
      e.preventDefault();
      if(!run){at=to=scrollY;last=performance.now();run=requestAnimationFrame(step)}
      to=Math.max(0,Math.min(document.documentElement.scrollHeight-innerHeight,to+e.deltaY*(e.deltaMode===1?33:1)));
    },{passive:false});
    addEventListener('keydown',stop);addEventListener('pointerdown',stop);
  }

  // Đếm lượt mở trang và lượt bấm tải, chỉ ở trang GitHub: không cookie, máy chủ chỉ cộng vào tổng số của ngày.
  if(location.hostname==='shuchan.github.io'&&navigator.sendBeacon&&!navigator.webdriver){
    var tu=(/[?&]tu=(\w+)/.exec(location.search)||[])[1]||(/(tiktok|facebook|zalo|youtube|google|github)\./.exec(document.referrer.split('/')[2]||'')||[])[1]||'';
    var dem=function(o){navigator.sendBeacon('https://bao-loi.tranngocthuat-4691.workers.dev/web',JSON.stringify(o))};
    var ngay=new Date().toISOString().slice(0,10),xem='';
    try{xem=localStorage.getItem('hue-xem')}catch(e){}
    if(xem!==ngay){keep('hue-xem',ngay);dem({tu:tu})}
    all('a[href*="/releases/latest/download/"]').forEach(function(a){a.addEventListener('click',function(){dem({tu:tu,tai:a.href.split('/').pop()})})});
  }
})();

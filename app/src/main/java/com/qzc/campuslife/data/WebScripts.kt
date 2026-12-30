package com.qzc.campuslife.data

/** 教务 / CAS / 门户页面注入的 JS 脚本集中存放，避免散落在各界面文件里。 */
object WebScripts {
    const val GRAB_JS = """
(function(){
  var BLOCKS=[[1,2],[3,4],[5],[6,7],[8,9],[10,11,12],[13]];
  var ORD={1:[1,2],2:[3,4],3:[5],4:[6,7],5:[8,9],6:[10,11,12],7:[13]};
  var stat={cells:0,parsed:0,skipped:0,samples:[]};

  function pairs(mn,mx){
    var out=[];
    if(!mn) return out;
    if(!mx||mx<mn) mx=mn;
    for(var i=0;i<BLOCKS.length;i++){
      var b=BLOCKS[i], lo=b[0], hi=b[b.length-1];
      if(hi<mn||lo>mx) continue;
      var a=Math.max(lo,mn), z=Math.min(hi,mx);
      out.push(a===z?('第'+a+'节'):('第'+a+'-'+z+'节'));
    }
    return out;
  }
  /** 直接读 innerText 在这台机器上不带换行，必须先把 <br> 换回换行再取文本 */
  function cellText(cell){
    try{
      var h=(cell.innerHTML||'').replace(/<br\s*\/?>/gi,'\n').replace(/<\/(p|div|li|tr)>/gi,'\n');
      var d=document.createElement('div'); d.innerHTML=h;
      return (d.textContent||'')+'\n';
    }catch(e){ return cell.innerText||''; }
  }
  function norm(s){ return (s||'').replace(/\u00a0/g,' ').replace(/\r/g,''); }
  function linesOf(txt){
    return norm(txt).split(/\n+/).map(function(x){return x.replace(/\s+$/,'').trim()})
      .filter(function(x){return x.length>0});
  }
  function isTeacher(l){
    return /讲师|副教授|教授|医师|工程师|研究员|助教/.test(l) || /--$/.test(l) || /^\S+（人工）/.test(l);
  }
  function isSummary(l){ return /^(通知单编号|班级|备注)/.test(l) || /^\(+理论|^\(+实践/.test(l); }
  function weekText(s){ return (s||'').replace(/，/g,',').replace(/、/g,',').replace(/~/g,'-'); }

  /** 详情行：2,4-13(周)[03-04节] / 10,13,15(周)[10-11节] */
  var DETAIL=/(?:第)?(\d[\d,，、\-~]*)\s*[（(]\s*周\s*[)）]\s*[\[［]\s*([\d\-,，]+)\s*节/;
  /** 摘要行里的周次：3-16(周) / 1-16周 */
  function weekOf(l){
    var m=l.match(/(?:第)?(\d[\d,，、\-~]*)\s*[（(]\s*周\s*[)）]/);
    if(!m) m=l.match(/(?:第)?(\d[\d,，、\-~]*)\s*周/);
    return m?weekText(m[1]):'';
  }
  function rowSections(label){
    var lab=(label||'').replace(/\s/g,'');
    var m=lab.match(/[（(]([\d,，]+)小节[)）]/);
    if(m){
      var ns=(m[1].match(/\d+/g)||[]).map(function(x){return parseInt(x,10)});
      if(ns.length) return [Math.min.apply(null,ns), Math.max.apply(null,ns)];
    }
    var m2=lab.match(/第(\d+)大节/);
    if(m2 && ORD[parseInt(m2[1],10)]){
      var o=ORD[parseInt(m2[1],10)];
      return [o[0], o[o.length-1]];
    }
    return [0,0];
  }
  function rowLabel(cell){
    var parts=[].slice.call(cell.querySelectorAll('*')).map(function(e){return e.innerText||''});
    return ((cell.innerText||'')+' '+parts.join(' ')).replace(/\s+/g,' ');
  }

  /** 详情驱动：一门课一条，按大节拆成多个格子 */
  function parseDetailCell(txt, day, rowMin, rowMax, out){
    var lines=linesOf(txt), hit=0;
    for(var i=0;i<lines.length;i++){
      var m=DETAIL.exec(lines[i]);
      if(!m) continue;
      var wt=weekText(m[1]);
      var ns=(m[2].match(/\d+/g)||[]).map(function(x){return parseInt(x,10)});
      if(!ns.length) continue;
      var j=i-1, name='';
      while(j>=0){
        var l=lines[j];
        if(isTeacher(l)||isSummary(l)||weekOf(l)){ j--; continue; }
        name=l;
        if(name.charAt(0)==='(' && j-1>=0) name=lines[j-1]+name;
        break;
      }
      if(!name) continue;
      var place='';
      for(var k=i+1;k<Math.min(i+5,lines.length);k++){
        if(lines[k].indexOf('【')>=0){
          var t=lines[k].replace(/^【[^】]*】/,'').trim();
          if(!t && k+1<lines.length && lines[k+1].indexOf('【')<0) t=lines[k+1].trim();
          if(t){ place=t; break; }
        }
      }
      if(!place){
        for(var k2=i+1;k2<lines.length;k2++){
          if(/楼|馆|场|机房|教室|中心|语音|报告厅/.test(lines[k2])){ place=lines[k2]; break; }
        }
      }
      var labels=pairs(Math.min.apply(null,ns), Math.max.apply(null,ns));
      if(!labels.length) labels=['第'+Math.min.apply(null,ns)+'节'];
      stat.cells++;
      hit++;
      labels.forEach(function(sec){
        out.push({t:name.trim(),p:place.trim(),d:day,s:sec,wt:wt});
        stat.parsed++;
      });
    }
    return hit;
  }

  /** 摘要驱动：没有详情行的格子，节次用行首大节 */
  function parseSummaryCell(txt, day, rowMin, rowMax, out){
    norm(txt).split(/-{3,}/).forEach(function(ch){
      var lines=linesOf(ch);
      if(!lines.length) return;
      var name=lines[0].replace(/\s+/g,' ').trim();
      if(!name||/^(无|未排课|空|-)$/.test(name)) return;
      if(isSummary(name)) return;
      var wt='';
      for(var i=0;i<lines.length;i++){ wt=weekOf(lines[i]); if(wt) break; }
      if(!wt){ stat.skipped++; if(stat.samples.length<6) stat.samples.push((name+' | '+lines.join(' / ')).slice(0,140)); return; }
      var place='';
      for(var k=lines.length-1;k>=1;k--){
        if(weekOf(lines[k])) continue;
        if(/楼|馆|场|机房|教室|中心|语音|报告厅/.test(lines[k])){ place=lines[k]; break; }
      }
      if(!place) place=lines[lines.length-1];
      var labels=pairs(rowMin,rowMax);
      if(!labels.length) { stat.skipped++; return; }
      stat.cells++;
      labels.forEach(function(sec){
        out.push({t:name,p:place.trim(),d:day,s:sec,wt:wt});
        stat.parsed++;
      });
    });
  }

  function parseTable(root){
    stat={cells:0,parsed:0,skipped:0,samples:[]};
    var tables=[].slice.call(root.querySelectorAll('table'));
    var best=null,score=-1;
    tables.forEach(function(t){
      var txt=t.innerText||t.textContent||'';
      if(txt.indexOf('星期')<0) return;
      var s=t.querySelectorAll('td').length+(txt.match(/星期/g)||[]).length*20;
      if(s>score){score=s;best=t;}
    });
    if(!best) return null;

    var rows=best.rows, grid=[];
    for(var r=0;r<rows.length;r++){
      var cells=rows[r].cells,c=0;
      for(var i=0;i<cells.length;i++){
        var cell=cells[i];
        while(grid[r]&&grid[r][c]!==undefined) c++;
        var cs=cell.colSpan||1, rs=cell.rowSpan||1;
        for(var rr=0;rr<rs;rr++){
          grid[r+rr]=grid[r+rr]||[];
          for(var cc=0;cc<cs;cc++){ grid[r+rr][c+cc]={cell:cell,first:(rr===0&&cc===0)}; }
        }
        c+=cs;
      }
    }

    var dayCol={}, dayHeaderEnd=0, dayMap={'一':1,'二':2,'三':3,'四':4,'五':5,'六':6,'日':7,'天':7};
    for(var r2=0;r2<Math.min(4,grid.length);r2++){
      var line=grid[r2]||[];
      for(var c2=0;c2<line.length;c2++){
        var g=line[c2];
        if(!g||!g.first) continue;
        var t0=(g.cell.innerText||g.cell.textContent||'').replace(/\s/g,'');
        var m=t0.match(/星期([一二三四五六日天])/);
        if(m){dayCol[c2]=dayMap[m[1]];dayHeaderEnd=Math.max(dayHeaderEnd,r2+1);}
      }
    }

    var out=[];
    for(var r3=dayHeaderEnd;r3<grid.length;r3++){
      var line3=grid[r3]||[], rowMin=0, rowMax=0;
      for(var c3=0;c3<line3.length;c3++){
        var g3=line3[c3];
        if(!g3||!g3.first) continue;
        if(dayCol[c3]) continue;
        var rs3=rowSections(cellText(g3.cell).replace(/\s+/g,' '));
        if(rs3[0]){rowMin=rs3[0]; rowMax=rs3[1];break;}
      }
      for(var key in dayCol){
        var c4=parseInt(key,10), g4=line3[c4];
        if(!g4||!g4.first) continue;
        var body=cellText(g4.cell);
        if(body.replace(/\s/g,'').length<2) continue;
        if(parseDetailCell(body, dayCol[key], rowMin, rowMax, out)===0){
          parseSummaryCell(body, dayCol[key], rowMin, rowMax, out);
        }
      }
    }

    // 同一门课同一节次重复出现（摘要+详情、或页面里有两份表）只留一条，地点取信息最全的那条
    var seen={}, order=[], uniq=[];
    out.forEach(function(it){
      var k=it.d+'|'+it.s+'|'+it.t+'|'+it.wt;
      var old=seen[k];
      if(old===undefined){ seen[k]=uniq.length; uniq.push(it); return; }
      if((it.p||'').length>(uniq[old].p||'').length) uniq[old]=it;
    });
    return uniq;
  }

  function termOf(doc){
    var el=doc.querySelector('#xnxqid,select[name=xnxqid],input[name=xnxqid],#xnxq,select[name=xnxq]');
    if(el){
      var op=el.options && el.options[el.selectedIndex];
      return (op && (op.value||op.textContent)) || el.value || el.textContent || '';
    }
    var t=(doc.body ? doc.body.textContent : doc.textContent)||'';
    var m=t.match(/(\d{4}\s*[-－/]\s*\d{4}\s*(?:学年)?\s*[-－/]?\s*(?:第)?[12一二]\s*(?:学期)?)/);
    return m ? m[1] : '';
  }
  function isLogin(doc){
    return !!doc.querySelector('#loginForm,#userAccount,#userPassword,input[type=password]');
  }
  function done(items,term){
    if(items && items.length){
      campusBridge.post(JSON.stringify({type:'grabbed', items:items, stat:stat,term:term||''}));
    }else{
      campusBridge.post(JSON.stringify({type:'unparsed'}));
    }
  }

  try{
    fetch('/jsxsd/xskb/xskb_list.do',{credentials:'include'})
      .then(function(r){
        if(!r.ok) throw Error('http');
        if(new URL(r.url).origin!==location.origin) throw Error('origin');
        return r.text();
      })
      .then(function(t){
        var doc=new DOMParser().parseFromString(t,'text/html');
        if(isLogin(doc)){
          campusBridge.post(JSON.stringify({type:'login', filled:false}));
          return;
        }
        var items=parseTable(doc);
        if(items && items.length){ done(items,termOf(doc)); return; }
        done(parseTable(document),termOf(document));
      })
      .catch(function(){
        var items=parseTable(document);
        if(items && items.length){done(items,termOf(document));}
        else campusBridge.post(JSON.stringify({type:'network'}));
      });
  }catch(e){
    done(parseTable(document),termOf(document));
  }
})()
"""
    const val GRAB_EXAM_JS = """
(function(){
  function txt(el){ return (el.innerText||el.textContent||'').replace(/\s+/g,' ').trim(); }
  function norm(s){ return (s||'').replace(/\s/g,''); }
  var confirmedEmpty=false;
  function parseTables(root,allowEmpty){
    var out=[];
    var tables=[].slice.call(root.querySelectorAll('table'));
    for(var ti=0;ti<tables.length;ti++){
      var rows=[].slice.call(tables[ti].rows||[]);
      if(rows.length<2) continue;
      for(var hi=0;hi<Math.min(4,rows.length);hi++){
        var head=[].slice.call(rows[hi].cells).map(txt);
        var joined=norm(head.join('|'));
        if(!/考试|时间|地点|考场|座位/.test(joined)) continue;
        var cName=-1,cTime=-1,cPlace=-1,cSeat=-1,cNo=-1,k,h;
        for(k=0;k<head.length;k++){
          h=norm(head[k]);
          if(cName<0 && /^(课程名称|科目名称|考试名称|课程名|科目)$/.test(h)) cName=k;
          if(cTime<0 && /^(考试时间|考试日期|时间|日期)$/.test(h)) cTime=k;
          if(cPlace<0 && /^(考场|考试地点|地点|教室)$/.test(h)) cPlace=k;
          if(cSeat<0 && /^座位号?$/.test(h)) cSeat=k;
          if(cNo<0 && /^序号$/.test(h)) cNo=k;
        }
        for(k=0;k<head.length && cName<0;k++){ if(/课程|科目/.test(norm(head[k]))) cName=k; }
        for(k=0;k<head.length && cTime<0;k++){ if(/时间|日期/.test(norm(head[k]))) cTime=k; }
        for(k=0;k<head.length && cPlace<0;k++){ if(/地点|教室|考场/.test(norm(head[k]))) cPlace=k; }
        if(cTime<0 && cPlace<0) continue;
        // Positive empty result only for a requested semester and a recognizable examination table.
        // A blank/unrecognized page or generic empty query form is never treated as success.
        if(allowEmpty && cName>=0 && /考试|考场/.test(joined)){
          for(var ei=hi+1;ei<rows.length;ei++){
            var emptyText=norm(txt(rows[ei]));
            if(/^(暂无考试安排|无考试安排|没有考试安排|未查询到数据|没有查询到数据|暂无数据|没有数据)[。！!\.]?$/.test(emptyText)) confirmedEmpty=true;
          }
        }
        var got=[];
        for(var ri=hi+1;ri<rows.length;ri++){
          var cs=[].slice.call(rows[ri].cells).map(txt);
          var n=cName>=0?(cs[cName]||''):'';
          if(!n && cNo>=0) n=(cs[cNo+1]||'');
          var t=cTime>=0?(cs[cTime]||''):'';
          var p=cPlace>=0?(cs[cPlace]||''):'';
          var s=cSeat>=0?(cs[cSeat]||''):'';
          if(!n) continue;
          if(/^(序号|课程名称|课程编号|课程|科目|未查询到数据)$/.test(norm(n))) continue;
          if(!t && !p) continue;
          got.push({n:n,t:t,p:p,s:s});
          if(got.length>=300) break;
        }
        if(got.length) out=out.concat(got);
        if(out.length) return out;
      }
    }
    return out;
  }
  function scanFrames(){
    var r=[];
    try{ r=r.concat(parseTables(document,/\/xsksap_list/.test(location.pathname) && !!termOf(document))); }catch(e){}
    var fs=[];
    try{ fs=[].slice.call(document.querySelectorAll('iframe,frame')); }catch(e){}
    for(var i=0;i<fs.length;i++){
      try{
        var doc=fs[i].contentDocument;
        if(doc) r=r.concat(parseTables(doc,false));
      }catch(e){}
    }
    return r;
  }
  function finish(items){
    if(items && items.length){
      campusBridge.post(JSON.stringify({type:'grabbed',items:items}));
    }else if(confirmedEmpty){
      campusBridge.post(JSON.stringify({type:'grabbed',items:[],emptyConfirmed:true}));
    }else{
      campusBridge.post(JSON.stringify({type:'unparsed'}));
    }
  }
  function isLogin(t){
    return !!new DOMParser().parseFromString(t,'text/html').querySelector('#loginForm,#userAccount,#userPassword,input[type=password]');
  }
  function termOf(doc){
    try{
      var el=doc.querySelector('#xnxqid');
      if(!el) return '';
      if(el.tagName==='SELECT'){
        var op=el.options[el.selectedIndex];
        return (op && op.value) || el.value || '';
      }
      return el.value || '';
    }catch(e){ return ''; }
  }

  var now=scanFrames();
  if(now && now.length){ finish(now); return; }

  function get(u){
    return fetch(u,{credentials:'include'}).then(function(r){ if(!r.ok || new URL(r.url).origin!==location.origin) throw Error('network'); return r.text(); });
  }
  function parseHtml(t){
    return new DOMParser().parseFromString(t,'text/html');
  }

  var steps=['/jsxsd/xsks/xsksap_query','/jsxsd/xsks/xsksap_list'];
  var t0=termOf(document);
  if(t0) steps.unshift('/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(t0));

  var i=0;
  function next(){
    if(i>=steps.length){ finish(scanFrames()); return; }
    var u=steps[i++];
    get(u).then(function(t){
      if(isLogin(t)){ campusBridge.post(JSON.stringify({type:'login',filled:false})); return; }
      var d=parseHtml(t);
      var items=parseTables(d,/xsksap_list\?xnxqid=.+/.test(u));
      if((items && items.length)||confirmedEmpty){ finish(items); return; }
      if(u.indexOf('xsksap_query')>=0){
        var v=termOf(d);
        if(v){
          get('/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(v)).then(function(t2){
            if(isLogin(t2)){ campusBridge.post(JSON.stringify({type:'login',filled:false})); return; }
            var it2=parseTables(parseHtml(t2),true);
            if((it2 && it2.length)||confirmedEmpty){ finish(it2); } else { next(); }
          }).catch(function(){ next(); });
          return;
        }
      }
      next();
    }).catch(function(){ next(); });
  }
  next();
})()
"""
    const val PORTAL_FILL_JS = """
function(u,p,auto,last){
  try{
    var pw = document.querySelector('input[type=password]');
    if(!pw){
      if(last && window.portalBridge) window.portalBridge.nofield();
      return;
    }
    var form = pw.form || document;
    var texts = [].slice.call(form.querySelectorAll('input[type=text],input:not([type])'));
    function set(el,v){
      if(!el||!v) return;
      if(el.dataset && el.dataset.cfFilled==='1') return;
      el.value=v;
      if(el.dataset) el.dataset.cfFilled='1';
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
    }
    if(texts.length) set(texts[0],u);
    set(pw,p);
    window.portalBridge && window.portalBridge.done();
    if(auto){
      // 先把门户自己的登录请求记录下来（诊断），再点登录
      try{
        if(!window.__cfCap){
          window.__cfCap = 1;
          document.addEventListener('submit', function(ev){
            try{
              var f = ev.target, o = {t:'submit', action:f.action, method:(f.method||'get').toUpperCase()};
              [].forEach.call(f.elements||[], function(e){ if(e.name) o[e.name]=e.value; });
              window.portalBridge && window.portalBridge.log(JSON.stringify(o));
            }catch(e){}
          }, true);
          var ox = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function(m,u){
            try{ window.portalBridge && window.portalBridge.log(JSON.stringify({t:'xhr', m:m, u:String(u)})); }catch(e){}
            return ox.apply(this, arguments);
          };
          var os = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function(b){
            try{ if(b) window.portalBridge && window.portalBridge.log(JSON.stringify({t:'xhrbody', b:String(b).slice(0,2000)})); }catch(e){}
            return os.apply(this, arguments);
          };
        }
      }catch(e){}
      var btn = form.querySelector('input[type=submit],button[type=submit],button');
      if(btn){ btn.click(); }
      else if(form.requestSubmit){ form.requestSubmit(); }
      else { form.submit(); }
    }
  }catch(e){}
}
"""
}

package com.qzc.campuslife.data

/** 教务 / CAS / 门户页面注入的 JS 脚本集中存放，避免散落在各界面文件里。 */
object WebScripts {
    const val GRAB_JS = """
(function(){
  var BLOCKS=[[1,2],[3,4],[5],[6,7],[8,9],[10,11,12],[13]];
  var ORD={1:[1,2],2:[3,4],3:[5],4:[6,7],5:[8,9],6:[10,11,12],7:[13]};
  var stat={cells:0,parsed:0,skipped:0,missingWeek:0,missingSection:0,issues:[]};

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
  function norm(s){ return (s||'').replace(/[\u00a0\u200b]/g,' ').replace(/\r/g,'')
      .replace(/[０-９]/g,function(c){return String(c.charCodeAt(0)-65296);})
      .replace(/[—–－]/g,'-').replace(/～/g,'~'); }
  function linesOf(txt){
    return norm(txt).split(/\n+/).map(function(x){return x.replace(/\s+$/,'').trim()})
      .filter(function(x){return x.length>0});
  }
  function isTeacher(l){
    return /讲师|副教授|教授|医师|工程师|研究员|助教/.test(l) || /--$/.test(l) || /^\S+（人工）/.test(l);
  }
  function isSummary(l){ return /^(通知单编号|班级|备注)/.test(l) || /^\(+理论|^\(+实践/.test(l); }
  function weekText(s){ return norm(s).replace(/[，、；;]/g,',').replace(/[~至]/g,'-').replace(/\s/g,''); }

  // Accept the school's common week/period variants, preserving odd/even weeks.
  var DETAIL=/((?:第)?\d[\d,，、\-~至\s]*(?:[（(]\s*(?:单|双)?\s*周\s*[)）]|周(?:[（(]\s*[单双](?:周)?\s*[)）])?))\s*[\[［【]\s*(?:第)?([\d\-,，、~至]+)\s*(?:小)?节/;
  function weekOf(l){
    var x=norm(l);
    var m=x.match(/(?:第)?(\d[\d,，、\-~至\s]*)\s*[（(]\s*([单双]?)\s*周\s*[)）]/);
    if(m)return weekText(m[1])+(m[2]||'');
    m=x.match(/(?:第)?(\d[\d,，、\-~至\s]*)\s*周(?:\s*[（(]\s*([单双])(?:周)?\s*[)）])?/);
    if(m)return weekText(m[1])+(m[2]||'');
    m=x.match(/(?:教学)?周次\s*[:：]\s*(\d[\d,，、\-~至\s]*)(?:[（(]\s*([单双])(?:周)?\s*[)）])?/);
    return m?weekText(m[1])+(m[2]||''):'';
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
    var m3=norm(lab).match(/(?:^|[（(])(?:第)?(\d{1,2})(?:[-~至](\d{1,2}))?(?:小)?节(?:[)）]|$)/);
    if(m3){
      var lo=parseInt(m3[1],10), hi=parseInt(m3[2]||m3[1],10);
      if(lo>=1 && hi>=lo && hi<=13)return [lo,hi];
    }
    return [0,0];
  }
  function rowLabel(cell){
    var parts=[].slice.call(cell.querySelectorAll('*')).map(function(e){return e.innerText||''});
    return ((cell.innerText||'')+' '+parts.join(' ')).replace(/\s+/g,' ');
  }

  function reportIssue(name,day,rowMin,rowMax,reason,wt){
    var labels=pairs(rowMin,rowMax);
    stat.skipped++;
    if(reason==='缺少可识别周次')stat.missingWeek++;
    if(reason==='缺少可识别节次')stat.missingSection++;
    stat.issues.push({t:(name||'').trim().slice(0,160),d:day,s:labels.join(' / '),wt:(wt||'').slice(0,100),reason:reason});
  }

  /** 详情驱动：一门课一条，按大节拆成多个格子 */
  function parseDetailCell(txt, day, rowMin, rowMax, out){
    var lines=linesOf(txt), hit=0;
    for(var i=0;i<lines.length;i++){
      var m=DETAIL.exec(lines[i]);
      if(!m) continue;
      var wt=weekOf(m[1]);
      if(!wt)continue;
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
      if(!name){reportIssue('',day,rowMin,rowMax,'缺少可识别课程名称',wt);hit++;continue;}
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
      if(!labels.length){reportIssue(name,day,rowMin,rowMax,'缺少可识别节次',wt);hit++;continue;}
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
      if(!name||/^(无|未排课|空|暂无课程|未安排课程|暂无安排|没有课程|无课|[-—.。…]+)$/.test(name.replace(/\s/g,''))) return;
      if(isSummary(name)) return;
      var wt='';
      for(var i=0;i<lines.length;i++){ wt=weekOf(lines[i]); if(wt) break; }
      if(!wt){ reportIssue(name,day,rowMin,rowMax,'缺少可识别周次',''); return; }
      var place='';
      for(var k=lines.length-1;k>=1;k--){
        if(weekOf(lines[k])) continue;
        if(/楼|馆|场|机房|教室|中心|语音|报告厅/.test(lines[k])){ place=lines[k]; break; }
      }
      if(!place) place=lines[lines.length-1];
      var labels=pairs(rowMin,rowMax);
      if(!labels.length) { reportIssue(name,day,rowMin,rowMax,'缺少可识别节次',wt); return; }
      stat.cells++;
      labels.forEach(function(sec){
        out.push({t:name,p:place.trim(),d:day,s:sec,wt:wt});
        stat.parsed++;
      });
    });
  }

  function parseTable(root){
    stat={cells:0,parsed:0,skipped:0,missingWeek:0,missingSection:0,issues:[]};
    var tables=[].slice.call(root.querySelectorAll('table'));
    var best=null,score=-1;
    tables.forEach(function(t){
      var txt=t.innerText||t.textContent||'';
      if(!/(?:星期|周)[一二三四五六日天]/.test(txt.replace(/\s/g,''))) return;
      var s=t.querySelectorAll('td').length+(txt.match(/星期|周[一二三四五六日天]/g)||[]).length*20;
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
        var m=t0.match(/^(?:星期|周)([一二三四五六日天])(?:[（(]?\d{1,2}[-/.月]\d{1,2}日?[）)]?)?$/);
        if(m){dayCol[c2]=dayMap[m[1]];dayHeaderEnd=Math.max(dayHeaderEnd,r2+1);}
      }
    }

    if(Object.keys(dayCol).length<5) return null;
    var out=[];
    for(var r3=dayHeaderEnd;r3<grid.length;r3++){
      var line3=grid[r3]||[], rowMin=0, rowMax=0;
      for(var c3=0;c3<line3.length;c3++){
        var g3=line3[c3];
        if(!g3) continue;
        if(dayCol[c3]) continue;
        var rs3=rowSections(cellText(g3.cell).replace(/\s+/g,' '));
        if(rs3[0]){rowMin=rs3[0]; rowMax=rs3[1];break;}
      }
      for(var key in dayCol){
        var c4=parseInt(key,10), g4=line3[c4];
        if(!g4||!g4.first) continue;
        var body=cellText(g4.cell);
        if(!body.trim()) continue;
        // Footnotes spanning several weekdays aren't course cells.
        if((g4.cell.colSpan||1)>1 && !rowMin && /^(备注|说明|注[:：]|课程说明|课表说明|统计|制表|打印)/.test(body.trim()))continue;
        // Keep separately delimited courses independently diagnosable even in a mixed cell.
        norm(body).split(/-{3,}/).forEach(function(chunk){
          if(parseDetailCell(chunk, dayCol[key], rowMin, rowMax, out)===0){
            parseSummaryCell(chunk, dayCol[key], rowMin, rowMax, out);
          }
        });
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
    return !!doc.querySelector('#loginForm,#userAccount,#userPassword') ||
      (!!doc.querySelector('input[type=password]') && !!doc.querySelector('input[name=username],#username'));
  }
  function done(items,term){
    campusBridge.post(JSON.stringify({type:'grabbed',items:items,stat:stat,term:term||''}));
  }
  var partial=null;
  function retainPartial(items,term){
    if(!items||!items.length)return;
    var candidate={items:items,term:term||'',stat:Object.assign({},stat)};
    if(!partial){partial=candidate;return;}
    // Never mix semesters without an explicit matching term.
    if(candidate.term && candidate.term===partial.term){
      var records=new Map();
      partial.items.concat(candidate.items).forEach(function(i){records.set(i.d+'|'+i.s+'|'+i.t+'|'+i.wt,i);});
      var merged=Array.from(records.values());
      if(candidate.stat.skipped<partial.stat.skipped)partial=candidate;
      partial.items=merged;
      partial.stat.parsed=merged.length;
    }else if(candidate.items.length>partial.items.length){partial=candidate;}
  }
  function scanCurrent(root,depth){
    if(!root || depth>4)return null;
    try{
      if(root.location && root.location.origin!==location.origin)return null;
      if(!isLogin(root)){
        var items=parseTable(root);
        if(items && items.length && stat.skipped===0)return {items:items,term:termOf(root)};
        retainPartial(items,termOf(root));
      }
      var frames=root.querySelectorAll('frame,iframe');
      for(var j=0;j<frames.length;j++){
        try{
          var hit=scanCurrent(frames[j].contentDocument,depth+1);
          if(hit)return hit;
        }catch(e){}
      }
    }catch(e){}
    return null;
  }
  function decode(r){
    return r.arrayBuffer().then(function(buf){
      var ct=r.headers.get('content-type')||'';
      var cs=(ct.match(/charset\s*=\s*["']?([\w-]+)/i)||[])[1];
      var first=new TextDecoder('utf-8').decode(buf);
      if(!cs)cs=(first.slice(0,4096).match(/charset\s*=\s*["']?([\w-]+)/i)||[])[1];
      if(cs && !/^utf-?8$/i.test(cs)){
        try{return new TextDecoder(cs).decode(buf);}catch(e){}
      }
      return first;
    });
  }
  var visible=scanCurrent(document,0);
  if(visible){done(visible.items,visible.term);return;}
  var steps=['/jsxsd/xskb/xskb_list.do','/jsxsd/xskb/xskb_list'];
  var sawLogin=false, sawResponse=false;
  function next(){
    if(!steps.length){
      var again=scanCurrent(document,0);
      if(again){done(again.items,again.term);return;}
      campusBridge.post(JSON.stringify(partial?{type:'grabbed',items:partial.items,term:partial.term,stat:partial.stat}:{type:sawResponse?'unparsed':sawLogin?'login':'network'}));
      return;
    }
    fetch(steps.shift(),{credentials:'include',cache:'no-store'})
      .then(function(r){
        if(!r.ok || new URL(r.url).origin!==location.origin)throw Error('network');
        return decode(r);
      })
      .then(function(t){
        var doc=new DOMParser().parseFromString(t,'text/html');
        if(isLogin(doc)){sawLogin=true;next();return;}
        sawResponse=true;
        var items=parseTable(doc);
        if(items&&items.length&&stat.skipped===0){done(items,termOf(doc));return;}
        retainPartial(items,termOf(doc));
        next();
      }).catch(function(){next();});
  }
  next();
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
  function scanFrames(root,depth){
    var r=[];
    root=root||document; depth=depth||0;
    if(depth>4)return r;
    try{
      if(root.location&&root.location.origin!==location.origin)return r;
      var path=root.location?root.location.pathname:'';
      r=parseTables(root,/\/xsksap_list/.test(path)&&!!termOf(root));
      if(r.length)return r;
      var fs=root.querySelectorAll('iframe,frame');
      for(var i=0;i<fs.length;i++){
        try{
          var doc=fs[i].contentDocument;
          if(doc){
            var hit=scanFrames(doc,depth+1);
            if(hit.length)return hit;
          }
        }catch(e){}
      }
    }catch(e){}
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
    var doc=new DOMParser().parseFromString(t,'text/html');
    return !!doc.querySelector('#loginForm,#userAccount,#userPassword') ||
      (!!doc.querySelector('input[type=password]') && !!doc.querySelector('input[name=username],#username'));
  }
  function termOf(doc){
    try{
      var el=doc.querySelector('#xnxqid,select[name=xnxqid],input[name=xnxqid],#xnxq,select[name=xnxq]');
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

  var sawLogin=false,sawResponse=false;
  function get(u,options){
    var opts=options||{};
    opts.credentials='include';opts.cache='no-store';
    return fetch(u,opts).then(function(r){
      if(!r.ok || new URL(r.url).origin!==location.origin)throw Error('network');
      return r.arrayBuffer().then(function(buf){
        var ct=r.headers.get('content-type')||'';
        var cs=(ct.match(/charset\s*=\s*["']?([\w-]+)/i)||[])[1];
        var decoded=new TextDecoder('utf-8').decode(buf);
        if(!cs)cs=(decoded.slice(0,4096).match(/charset\s*=\s*["']?([\w-]+)/i)||[])[1];
        if(cs&&!/^utf-?8$/i.test(cs)){try{return new TextDecoder(cs).decode(buf);}catch(e){}}
        return decoded;
      });
    });
  }
  function parseHtml(t){ return new DOMParser().parseFromString(t,'text/html'); }
  var steps=['/jsxsd/xsks/xsksap_query','/jsxsd/xsks/xsksap_list'];
  var t0=termOf(document);
  if(t0)steps.unshift('/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(t0));
  function inspect(t,allowEmpty){
    if(isLogin(t)){sawLogin=true;return null;}
    sawResponse=true;
    return parseTables(parseHtml(t),allowEmpty);
  }
  function querySelected(d,v){
    var u='/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(v);
    get(u).then(function(t){
      var items=inspect(t,true);
      if(items&&items.length||confirmedEmpty){finish(items);return;}
      // Use the school's own read-only query form when it explicitly uses POST.
      var f=Array.from(d.querySelectorAll('form')).find(function(el){
        try{
          var url=new URL(el.getAttribute('action')||'',location.origin+'/jsxsd/xsks/xsksap_query');
          return url.origin===location.origin && /^\/jsxsd\/xsks\/xsksap_list(?:\.do)?$/.test(url.pathname)
            && (el.getAttribute('method')||'').toLowerCase()==='post';
        }catch(e){return false;}
      });
      if(!f){next();return;}
      var action=new URL(f.getAttribute('action'),location.origin+'/jsxsd/xsks/xsksap_query');
      var field=f.querySelector('[name=xnxqid],[name=xnxq]');
      if(!field){next();return;}
      var body=new URLSearchParams();body.set(field.name,v);
      get(action.pathname,{method:'POST',body:body}).then(function(t2){
        var items2=inspect(t2,true);
        if(items2&&items2.length||confirmedEmpty){finish(items2);return;}
        next();
      }).catch(function(){next();});
    }).catch(function(){next();});
  }
  function next(){
    if(!steps.length){
      var last=scanFrames();
      if(last.length||confirmedEmpty){finish(last);return;}
      campusBridge.post(JSON.stringify({type:sawResponse?'unparsed':sawLogin?'login':'network'}));return;
    }
    var u=steps.shift();
    get(u).then(function(t){
      var items=inspect(t,/xsksap_list\?xnxqid=.+/.test(u));
      if(items&&items.length||confirmedEmpty){finish(items);return;}
      if(!items){next();return;}
      if(u.indexOf('xsksap_query')>=0){
        var d=parseHtml(t), v=termOf(d);
        if(v){querySelected(d,v);return;}
      }
      next();
    }).catch(function(){next();});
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

const fs=require('fs'), path=require('path');
const root=process.argv[2];
const mode=process.argv[3]||'stats';
const pkgJsonCache=new Map();
function pj(dir){ if(pkgJsonCache.has(dir)) return pkgJsonCache.get(dir); let v=null; try{ v=JSON.parse(fs.readFileSync(path.join(dir,'package.json'),'utf8')); }catch{} pkgJsonCache.set(dir,v); return v; }
const dropPkgs=new Set(['@deepseek-ai/libreoffice-kit-win32-x64','@deepseek-ai/libreoffice-kit-darwin-arm64','@deepseek-ai/libreoffice-kit-darwin-x64','@img/sharp-win32-x64','@img/sharp-darwin-arm64','@img/sharp-darwin-x64','@koromix/koffi-win32-x64','@koromix/koffi-darwin-x64','@koromix/koffi-darwin-arm64','@vscode/ripgrep-win32-x64','node-addon-require-builtin-win32-x64-msvc','sherpa-onnx-win-x64']);
const dropTopDirs=new Set(['src','docs','doc','test','tests','__tests__','benchmark','benchmarks','coverage','example','examples','fuzz','.github','.vscode','.circleci','third_party']);
const dropRootMd=/^(readme|changelog|history|changes|contributing|code_of_conduct|security|authors|notice|license|licence|readme\.zh|readme\.en)(\.|$)/i;
function pkgRootOf(file){
  let d=path.dirname(file);
  while(d.startsWith(root)){
    const manifest=path.join(d,'package.json');
    if(fs.existsSync(manifest)){
      const j=pj(d);
      if(j && typeof j.name==='string' && j.name) return d;
    }
    const up=path.dirname(d); if(up===d) break; d=up;
  }
  return root;
}
function pkgNameOf(pkgRoot){
  const rel=path.relative(root,pkgRoot).split(path.sep);
  // scoped package or node_modules-nested; simply take last two if scope
  let i=rel.lastIndexOf('node_modules'); let tail=rel.slice(i+1);
  if(tail.length>=2 && tail[0].startsWith('@')) return tail[0]+'/'+tail[1];
  return tail[0]||'';
}
function pkgSrcNeeded(pkg){
  if(!pkg) return false;
  const hit=(v)=>/^(\.[\/])?src\//.test(v);
  if(typeof pkg.main==='string' && hit(pkg.main)) return true;
  if(typeof pkg.module==='string' && hit(pkg.module)) return true;
  if(pkg.bin){ const vals=typeof pkg.bin==='string'?[pkg.bin]:Object.values(pkg.bin); if(vals.some(v=>typeof v==='string'&&hit(v))) return true; }
  const walk=(v)=>{ if(typeof v==='string'){ return !v.includes('*') && hit(v); } if(v&&typeof v==='object') return Object.values(v).some(walk); return false; };
  if(pkg.exports && walk(pkg.exports)) return true;
  return false;
}
const runtimeCache=new Map();
function hasRuntimeJs(pkgRoot){ if(runtimeCache.has(pkgRoot)) return runtimeCache.get(pkgRoot); let found=false; (function w(d){ for(const e of fs.readdirSync(d,{withFileTypes:true})){ const p=path.join(d,e.name); if(e.isDirectory()){ if(e.name==='src'||e.name==='node_modules'||e.name==='docs'||e.name==='test'||e.name==='tests') continue; w(p); } else if(/\.(js|cjs|mjs)$/i.test(e.name)){ found=true; return; } if(found) return; } })(pkgRoot); runtimeCache.set(pkgRoot,found); return found; }
function keep(file, pkgRoot, pkg){
  const rel=path.relative(pkgRoot,file).split(path.sep).join('/');
  const base=path.basename(file);
  const ext=path.extname(file).toLowerCase();
  if(rel==='package.json') return true;
  if(/\.map$/i.test(base)) return false;
  if(/\.d\.(ts|mts|cts)$/i.test(base)) return false;
  if(ext==='.node') return false;
  if(['.exe','.dll','.lib','.pdb','.a','.so','.dylib'].includes(ext)) return false;
  if(base==='.package-lock.json') return false;
  const parts=rel.split('/'); const top=parts.length>1?parts[0]:'';
  if(parts.length===1){
    if(dropRootMd.test(base) && base!=='README.i18n.yaml') return false;
    if(ext==='.ts'||ext==='.tsx'||ext==='.mts'||ext==='.cts') return false;
    return true;
  }
  if(dropTopDirs.has(top)) {
    // keep src only if package main/exports mention src
    if(top==='src'){
      if(pkgSrcNeeded(pkg)) return true;
      if(hasRuntimeJs(pkgRoot)) return false;
      return true;
    }
    return false;
  }
  if(top==='node_modules') return true;
  return true;
}
let kept=0, keptBytes=0, dropped=0, droppedBytes=0; const keepOut=[];
function walk(dir){
  for(const e of fs.readdirSync(dir,{withFileTypes:true})){
    const p=path.join(dir,e.name);
    if(e.isDirectory()){ walk(p); }
    else if(e.isFile()){
      // skip whole drop packages by checking ancestor names relative to root
      const relRoot=path.relative(root,p).split(path.sep);
      let drop=false;
      for(let i=0;i<relRoot.length-1;i++){ if(relRoot[i]==='node_modules' && i+1<relRoot.length){ const nm=relRoot[i+1]; const full=nm.startsWith('@') && i+2<relRoot.length ? nm+'/'+relRoot[i+2] : nm; if(dropPkgs.has(full)) {drop=true;break;} } }
      const pkgRoot=pkgRootOf(p); const pkg=pj(pkgRoot);
      let k=!drop && keep(p,pkgRoot,pkg);
      if(k && pkg && Array.isArray(pkg.os) && !pkg.os.includes('android') && !pkg.os.includes('linux')) k=false;
      const st=fs.statSync(p);
      if(k){ kept++; keptBytes+=st.size; if(mode==='list') keepOut.push(path.relative(root,p).split(path.sep).join('/')); }
      else { dropped++; droppedBytes+=st.size; }
    }
  }
}
walk(root);
console.log('kept',kept,(keptBytes/1048576).toFixed(1)+'MB','dropped',dropped,(droppedBytes/1048576).toFixed(1)+'MB');
if(mode==='list'){ fs.writeFileSync(process.argv[4], keepOut.join('\n')); console.log('wrote',keepOut.length,process.argv[4]); }





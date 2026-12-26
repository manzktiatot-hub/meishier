"""Package compact versions of the 34 food photos. Requires curl and ffmpeg."""
import json, os, subprocess, concurrent.futures
from pathlib import Path
def rows(): return json.loads(Path("scripts/foods.json").read_text())
stage=Path('.build/photos')
out=Path('assets/photos')
stage.mkdir(parents=True,exist_ok=True)
out.mkdir(exist_ok=True)
def pack(p):
    key=str(p.get('met',p.get('id')))
    src=stage/(key+'.jpg')
    tmp=stage/(key+'.part')
    if not src.exists():
        subprocess.run(['curl','--proto','=https','-fsS','--retry','2','--max-filesize','8000000','--max-time','25','-A','Meishier/1.5.1 (personal magazine)','-o',str(tmp),p['src']],check=True)
        tmp.replace(src)
    dest=out/(key+'.webp')
    for dim,q in [(512,70),(460,65),(400,60),(360,56)]:
        subprocess.run([os.environ.get('FFMPEG','ffmpeg'),'-v','error','-nostdin','-y','-i',str(src),'-frames:v','1','-vf',f"scale='min({dim},iw)':'min({dim},ih)':force_original_aspect_ratio=decrease:flags=lanczos",'-c:v','libwebp','-compression_level','6','-quality',str(q),str(dest)],check=True)
        if dest.stat().st_size<20500: break
    return dest.stat().st_size
with concurrent.futures.ThreadPoolExecutor(3) as pool:
    sizes=list(pool.map(pack,[p for p in rows() if p.get('src')]))
    print(len(sizes),sum(sizes),max(sizes))

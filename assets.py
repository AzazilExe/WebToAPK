"""Share the builder icon and web templates in one size-ordered asset set."""
from pathlib import Path
from struct import pack_into, unpack_from
import sys

root = Path(sys.argv[1])
pack = root / "pack"
assets = pack / "assets"
assets.mkdir()
sources = {
    "BACKGROUND": "bg.png", "FOREGROUND": "fg.xml", "LAUNCHER": "launcher.xml",
    "TABLE": "table.arsc", "MANIFEST": "manifest.xml", "DEX": "web.dex"
}
icons = {
    "res/mipmap-anydpi-v26/a.xml": "LAUNCHER",
    "res/mipmap-nodpi-v4/b.xml": "FOREGROUND",
    "res/mipmap-nodpi-v4/c.png": "BACKGROUND"
}
for path, key in icons.items():
    file = pack / path
    src = root / "assets" / sources[key]
    if key == "FOREGROUND":
        file.rename(src)
    elif file.read_bytes() != src.read_bytes():
        raise ValueError("Icon templates differ")

def order(key):
    return ((root / "assets" / sources[key]).stat().st_size, key)

# Both compiled manifests use short ASCII literals and no style spans.
def utf8(path):
    b=path.read_bytes()
    def u(i): return unpack_from("<I",b,i)[0]
    start=8+u(28)
    assert u(20)==u(24)==0 and start==36+4*u(16)
    out=bytearray(b[:start])
    pack_into("<I",out,24,256)
    offsets={}
    for i in range(36,start,4):
        p=start+u(i)
        data=b[p+2:p+2+2*b[p]].decode("utf-16le").encode("ascii")
        assert len(data)<128 and b[p+1]==0
        offsets[data]=i
        pack_into("<I",out,i,len(out)-start)
        out+=bytes([len(data)])*2+data+b"\0"
    out+=bytes(-len(out)%4)
    pack_into("<I",out,12,len(out)-8)
    out+=b[8+u(12):]
    pack_into("<I",out,4,len(out))
    path.write_bytes(out)
    return offsets,start,8+unpack_from("<I",out,12)[0]

def compact(path,paths=None):
    b=path.read_bytes()
    def u(i): return unpack_from("<I",b,i)[0]
    def put(a,i,x): pack_into("<I",a,i,x)
    assert u(20)==3 and u(28)==256 and u(32)==40
    out=bytearray(b[:52])
    for i in range(40,52,4):
        p=52+u(i)
        old=b[p+2:p+2+b[p+1]].decode()
        name=paths[old].encode() if paths else b"res/"+old.split("/")[-1].encode()
        put(out,i,len(out)-52)
        out+=bytes([len(name)])*2+name+b"\0"
    out+=bytes(-len(out)%4)
    put(out,16,len(out)-12)
    pkg=len(out)
    p=12+u(16)
    assert unpack_from("<H",b,p)[0]==0x200
    key_pool=p+u(p+276)
    size=unpack_from("<H",b,p+2)[0]
    out+=b[p:p+size]
    p+=size
    while p<len(b):
        kind,h,n=unpack_from("<HHI",b,p)
        chunk=bytearray(b[p:p+n])
        # Only numeric IDs are used. Share the key name across compiled entries.
        if kind==1 and p==key_pool:
            assert u(p+8)==(4 if paths else 3) and u(p+16)==256
            chunk=chunk[:32]+b"\x01\x01a\0"
            put(chunk,4,36)
            put(chunk,8,1)
            put(chunk,20,32)
            put(chunk,28,0)
        if kind==0x201:
            for j in range(u(p+12)):
                offset=u(p+h+4*j)
                if offset!=0xffffffff:
                    entry=u(p+16)+offset
                    assert u(p+entry) in (8,0x10010)
                    put(chunk,entry+4,0)
        # These configs only use density and SDK, both in the original 28 bytes.
        if kind==0x201 and h>48 and h==20+u(p+20) and not any(chunk[48:h]):
            del chunk[48:h]
            pack_into("<H",chunk,2,48)
            put(chunk,4,len(chunk))
            put(chunk,16,u(p+16)-h+48)
            put(chunk,20,28)
        out+=chunk
        p+=n
    put(out,pkg+4,len(out)-pkg)
    put(out,4,len(out))
    path.write_bytes(out)
    return pkg

pkg=compact(root/"assets"/"table.arsc")
utf8(pack/"AndroidManifest.xml")
offsets,pool,tail=utf8(root/"assets"/"manifest.xml")
names = {}
with (root / "Assets.java").open("w") as java:
    print("package com.webtoapk; final class Assets {", file=java)
    for key,literal in [("NAME",b"WEB_NAME"),("PACKAGE",b"app.web.placeholder")]:
        print(f" static final int {key}={offsets[literal]};",file=java)
    dex=(root/"assets"/"web.dex").read_bytes()
    def word(i): return unpack_from("<I",dex,i)[0]
    m=word(52)
    last=m+12*word(m)
    assert word(last)==m and [word(last-i) for i in (8,20,32)]==[0x1000,0x2000,0x2002]
    start=word(60)
    end=start+4*word(56)
    slots=range(start,end,4)
    slot,=[i for i in slots if dex[word(i):].startswith(b"\x0bhttps://abc\0")]
    url=word(slot)
    assert all((i>slot)==(word(i)>url) for i in slots)
    assert all(word(word(100)+24+32*i)>url for i in range(word(96)))
    for key,value in dict(ID=pkg+12,POOL=pool,TAIL=tail,MAP=m,LAST=last,URL=url,STRINGS=slot+4,END=end,CLASSES=word(100),COUNT=word(96)).items():
        print(f" static final int {key}={value};",file=java)
    for i, key in enumerate(sorted(sources, key=order)):
        file = root / "assets" / sources[key]
        name = chr(97+i) + file.suffix
        file.rename(assets / name)
        names[key] = "assets/" + name
        print(f' static final String {key}="{name}";', file=java)
    print("}", file=java)

compact(pack/"resources.arsc",{k:names[v] for k,v in icons.items()})

# Rebuild the UTF-8 resource path pool, keeping resource IDs and qualifiers.
from pathlib import Path
from struct import pack, unpack_from, pack_into
import sys
path=Path(sys.argv[1])
b=path.read_bytes()
def u(i): return unpack_from("<I",b,i)[0]
def put(a,i,x): pack_into("<I",a,i,x)
assert u(20)==3 and u(28)==256 and u(32)==40
out=bytearray(b[:52])
names=set()
for i in range(40,52,4):
    p=52+u(i)
    name=b[p+2:p+2+b[p+1]].split(b"/")[-1]
    names.add(name)
    name=b"res/"+name
    put(out,i,len(out)-52)
    out+=bytes([len(name)])*2+name+b"\0"
assert names=={b"a.xml",b"b.png",b"c.png"}
out+=bytes(-len(out)%4)
put(out,16,len(out)-12)
pkg=len(out)
p=12+u(16)
key_pool=p+u(p+276)
size=unpack_from("<H",b,p+2)[0]
out+=b[p:p+size]
p+=size
while p<len(b):
    kind,h,n=unpack_from("<HHI",b,p)
    chunk=bytearray(b[p:p+n])
    # Only numeric IDs are used. Share the key name across the three icon entries.
    if kind==1 and p==key_pool:
        assert u(p+8)==3 and u(p+16)==256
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
                assert u(p+entry)==8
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

# Drop the unused final R8 build marker in the web DEX. All other string
# indices and code offsets stay fixed. Only class data and the map move.
import hashlib, zlib
path=path.with_name("web.bin")
b=path.read_bytes()
m=u(52)
sections={u(i):i for i in range(m+4,len(b),12)}
count=u(56)-1
slot=u(60)+4*count
start=u(slot)
end=u(sections[0x2000]+8)
assert b[start+2:end].startswith(b'~~R8{') and b[end-2:end]==b'}\0'
assert u(sections[0x2002]+8)<start<end<m
assert sorted(sections,key=lambda k:u(sections[k]+8))[-3:]==[0x2002,0x2000,0x1000]
delta=end-start
# Each class ends in a concrete method with a nonzero ULEB128 code offset.
classes=b[end:m].rstrip(b"\0")
assert m-end-len(classes)<4
out=bytearray(b[:start]+classes)
out+=bytes(-len(out)%4)
move=m-len(out)
out+=b[m:]
put(out,slot,0)
put(out,56,count)
for kind in (1,0x2002): put(out,sections[kind]+4-move,count)
for i in range(u(100)+24,u(100)+32*u(96),32):
    if u(i): put(out,i,u(i)-delta)
put(out,sections[0x2000]+8-move,start)
put(out,sections[0x1000]+8-move,m-move)
put(out,32,len(out))
put(out,52,m-move)
put(out,104,u(104)-move)
out[12:32]=hashlib.sha1(out[32:]).digest()
put(out,8,zlib.adler32(out[12:]))
path.write_bytes(out)

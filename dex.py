from pathlib import Path
from struct import pack_into, unpack_from
import sys
path=Path(sys.argv[1])
def u(i): return unpack_from("<I",b,i)[0]
def put(a,i,x): pack_into("<I",a,i,x)
# Drop the unused final R8 build marker in the DEX. All other string
# indices and code offsets stay fixed. Only class data and the map move.
import hashlib, zlib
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

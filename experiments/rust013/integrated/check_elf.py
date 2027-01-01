import struct, subprocess, sys
from pathlib import Path
p=Path(sys.argv[1]); b=p.read_bytes()
def require(x,m):
    if not x: raise SystemExit('ELF: '+m)
require(b[:6]==b'\x7fELF\x02\x01','ELF64 little-endian necessário')
typ,machine=struct.unpack_from('<HH',b,16)
require(typ==3 and machine==183,'Biblioteca AArch64 necessária')
phoff=struct.unpack_from('<Q',b,32)[0]
size,n=struct.unpack_from('<HH',b,54)
require(size==56 and phoff+size*n<=len(b),'Program headers inválidos')
loads=0
for i in range(n):
    typ,flags,off,va,pa,fs,ms,align=struct.unpack_from('<IIQQQQQQ',b,phoff+i*size)
    if typ==1:
        loads+=1
        require(align>=16384 and (off-va)%16384==0,'LOAD sem alinhamento de 16 KiB')
require(loads>0,'Sem LOAD')
import re
dy=subprocess.check_output(['readelf','-dW',str(p)],text=True)
need=set(re.findall(r'\(NEEDED\).*?\[([^\]]+)\]',dy))
require(need <= {'libc.so','libdl.so','liblog.so','libm.so'},'Dependência não pública no APK: '+str(need))
require(re.search(r'\(SONAME\).*?\[liblumos007_policy\.so\]',dy),'SONAME divergente')
sy=subprocess.check_output(['readelf','--dyn-syms','--wide',str(p)],text=True)
for s in ('lumos006_abi','lumos006_delay_ms','lumos006_frame','lumos006_stat','lumos007_abi','lumos007_step'):
    require(any(line.split()[-1:]==[s] and ' GLOBAL ' in line and ' UND ' not in line for line in sy.splitlines()),'Exportação ausente: '+s)
print('LUMOS012_ELF_PASS',sorted(need))

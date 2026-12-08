"""Decode Android compressed NFC control logs; export latest LA config response."""
import argparse,base64,json,re,struct,zlib
from pathlib import Path


def parse_dump(path):
 text=path.read_text(encoding='utf-8-sig',errors='replace')
 sections=re.findall(r'--- BEGIN:NFCSNOOP_([^ (]+).*?---\s*([A-Za-z0-9+/=\s]+?)--- END:NFCSNOOP_\1 ---',text,re.S)
 result=[]
 for name,encoded in sections:
  blob=base64.b64decode(''.join(encoded.split()),validate=True)
  if len(blob)<9 or blob[0]!=1:raise ValueError('unknown snoop version')
  data=zlib.decompress(blob[9:]); offset=0;frames=[]
  while offset<len(data):
   if len(data)-offset<7:raise ValueError('short record header')
   n,delta,rx=struct.unpack_from('<HIB',data,offset);offset+=7
   if offset+n>len(data):raise ValueError('record exceeds snoop buffer')
   packet=data[offset:offset+n];offset+=n
   if rx not in (0,1):raise ValueError('invalid direction')
   frames.append({'section':name,'rx':bool(rx),'delta_us':delta,'packet':packet})
  result.extend(frames)
 return result


def get_latest_config(frames):
 for frame in reversed(frames):
  p=frame['packet']
  if frame['rx'] and len(p)>=5 and p[:2]==b'\x40\x03' and p[3]==0:
   values={};off=5
   for _ in range(p[4]):
    if off+2>len(p):raise ValueError('short config TLV')
    tag,n=p[off:off+2];off+=2
    if off+n>len(p):raise ValueError('short config value')
    values[f'{tag:02x}']=p[off:off+n].hex();off+=n
   if all(k in values for k in ['30','31','32','33']):
    return {'source_response_hex':p.hex(' '),'parameters':values,'uid_hex':values['33'],'sak_config_hex':values['32']}
 raise ValueError('no successful response containing all four LA parameters')


if __name__=='__main__':
 parser=argparse.ArgumentParser(description=__doc__)
 parser.add_argument('dump',type=Path);parser.add_argument('--config-out',type=Path)
 args=parser.parse_args();frames=parse_dump(args.dump)
 print('Decoded',len(frames),'NCI records')
 selected=[f for f in frames if len(f['packet'])>=2 and f['packet'][:2] in (b'\x20\x02',b'\x40\x02',b'\x20\x03',b'\x40\x03')]
 for frame in selected[-10:]:print(frame['section'],'RX' if frame['rx'] else 'TX',frame['packet'].hex(' '))
 if args.config_out:
  config=get_latest_config(frames)
  args.config_out.write_text(json.dumps(config,indent=2)+'\n',encoding='utf-8')
  print('Saved',args.config_out, json.dumps(config))

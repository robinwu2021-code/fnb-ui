import subprocess,os,re
M=[os.path.expanduser('~/.local/opt/mysql/bin/mysql'),'--no-defaults','-h127.0.0.1','-P3399','-uroot','--default-character-set=utf8mb4','-N','-r']
def q(s,db=None): return subprocess.run(M+([db] if db else [])+['-e',s],capture_output=True,text=True,check=True).stdout
def ddl(db,t): return q(f"show create table {db}.{t}").split('\t',1)[1].rstrip('\n')
def norm(s): return re.sub(r' AUTO_INCREMENT=\d+','',s)
have=set(q("select table_name from information_schema.tables where table_schema='fnbjoint'").split())
done=[];skipped=[]
for t in q("select table_name from information_schema.tables where table_schema='shopt_trade' and table_type='BASE TABLE'").split():
    if t in have:
        if norm(ddl('fnbjoint',t))==norm(ddl('shopt_trade',t)): continue
        if int(q(f"select count(*) from fnbjoint.{t}"))>0: skipped.append(t); continue
        q(f"set foreign_key_checks=0; drop table fnbjoint.{t}")
    subprocess.run(M+['fnbjoint'],input='set foreign_key_checks=0;\n'+ddl('shopt_trade',t)+';',text=True,check=True,capture_output=True); done.append(t)
print('replaced',len(done),'skipped(has rows)',skipped)

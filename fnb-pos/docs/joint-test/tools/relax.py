import subprocess,os
M=[os.path.expanduser('~/.local/opt/mysql/bin/mysql'),'--no-defaults','-h127.0.0.1','-P3399','-uroot','--default-character-set=utf8mb4','-N','-r']
def q(s): return subprocess.run(M+['-e',s],capture_output=True,text=True,check=True).stdout
rows=q("""select a.table_name,a.column_name,a.column_type,a.character_set_name,a.collation_name from information_schema.columns a
 join information_schema.columns b on b.table_schema='shopt_trade' and b.table_name=a.table_name and b.column_name=a.column_name
 where a.table_schema='fnbjoint' and a.is_nullable='NO' and a.column_default is null and a.extra='' and (b.is_nullable='YES')""").splitlines()
rows=[r.split('\t') for r in rows]
# 交易库基线里没有的列：同样放开，免得插入时报缺默认值
only=q("""select a.table_name,a.column_name,a.column_type,a.character_set_name,a.collation_name from information_schema.columns a
 where a.table_schema='fnbjoint' and a.is_nullable='NO' and a.column_default is null and a.extra='' and a.column_key=''
 and a.table_name in (select table_name from information_schema.tables where table_schema='shopt_trade')
 and not exists(select 1 from information_schema.columns b where b.table_schema='shopt_trade' and b.table_name=a.table_name and b.column_name=a.column_name)""").splitlines()
rows+=[r.split('\t') for r in only]
for t,c,ty,cs,co in rows:
    cl='' if cs=='NULL' else f' character set {cs} collate {co}'
    try: q(f"alter table fnbjoint.{t} modify `{c}` {ty}{cl} null"); print(t,c)
    except subprocess.CalledProcessError as e: print('skip',t,c,e.stderr[:100])

"""Prueba los dos JAR con bases temporales y cuentas ficticias. Requiere Java 21+."""
import hashlib
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess
import tempfile
import time
import uuid
from contextlib import ExitStack
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
def port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]

def call(base, path, method="GET", data=None, token=None, expected=200):
    headers = {"Content-Type": "application/octet-stream" if isinstance(data, bytes) else "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    body = data if isinstance(data, bytes) else None if data is None else json.dumps(data).encode()
    try:
        with urlopen(Request(base+path, body, headers, method=method), timeout=15) as resp:
            if expected is None:
                raw=resp.read()
                return resp.status, json.loads(raw) if raw and "application/json" in resp.headers.get("Content-Type","") else raw
            assert resp.status == expected
            raw = resp.read()
            if "application/octet-stream" in resp.headers.get("Content-Type",""):
                return raw
            return json.loads(raw) if raw else None
    except HTTPError as exc:
        if expected is None:
            return exc.code, None
        if exc.code != expected:
            raise AssertionError((method, path, exc.code, exc.read().decode())) from exc
        return None

def run(accounts, field, password):
    call(accounts, "/health")
    call(field, "/health")
    def credentials(email):
        return {"email":email+"@example.invalid","password":password,"name":email+" prueba"}
    def login(email):
        return call(accounts,"/accounts/login","POST",credentials(email))["token"]
    admin = login("admin")
    users = {}
    for name,role in [("jefe","Jefatura"),("tecnico","Técnico"),("cliente","Cliente"),("ajeno","Cliente")]:
        recovery=call(accounts,"/accounts/register","POST",credentials(name))
        assert len(recovery["recovery"])>=32
        if name=="cliente":
            recovered=call(accounts,"/accounts/recover","POST",{**credentials(name),**recovery})
            assert recovered != recovery
        users[name]=call(accounts,"/accounts/me",token=login(name))["id"]
    def assign(name,role,scope=""):
        call(accounts,"/accounts/"+users[name]+"/access","PUT",{"role":role,"scope":scope},admin)
    assign("jefe","Jefatura")
    boss=login("jefe")
    site,technician=(str(uuid.uuid4()) for _ in range(2))
    for key,kind in [(site,"sites"),(technician,"technicians")]:
        entry={"id":key,"kind":kind,"name":kind,"address":"Calle de prueba 123","client":"Empresa","email":"t@example.invalid","active":True}
        call(field,"/field/catalog/"+key,"PUT",entry,boss)
    inactive_site=str(uuid.uuid4())
    call(field,"/field/catalog/"+inactive_site,"PUT",{"id":inactive_site,"kind":"sites","name":"Local inactivo de prueba","address":"Calle de prueba 456","client":"Empresa de prueba","email":"","active":False},boss)
    eq=str(uuid.uuid4())
    call(field,"/field/equipment/"+eq,"PUT",{"id":eq,"site":site,"name":"Unidad exterior","location":"Azotea","active":True,"lastService":0},boss)
    assert call(field,"/field/equipment?site="+site,token=boss)[0]["name"]=="Unidad exterior"
    call(field,"/field/equipment/"+eq,"PUT",{"id":eq,"site":site,"name":"Unidad exterior renombrada","location":"Azotea","active":True,"lastService":0},boss)
    assert call(field,"/field/equipment?site="+site,token=boss)[0]["name"]=="Unidad exterior renombrada"
    duplicate_eq=str(uuid.uuid4())
    call(field,"/field/equipment/"+duplicate_eq,"PUT",{"id":duplicate_eq,"site":site,"name":"Equipo duplicado de prueba","location":"Patio","active":True,"lastService":0},boss)
    call(field,"/field/equipment/"+eq,"PUT",{"id":eq,"site":site,"name":"Equipo duplicado de prueba","location":"Azotea","active":True,"lastService":0},boss,expected=409)
    other_site=str(uuid.uuid4())
    call(field,"/field/catalog/"+other_site,"PUT",{"id":other_site,"kind":"sites","name":"Local alternativo de prueba","address":"Calle de prueba 789","client":"Empresa de prueba","email":"","active":True},boss)
    call(field,"/field/equipment/"+eq,"PUT",{"id":eq,"site":other_site,"name":"Intento de mover equipo","location":"Patio","active":True,"lastService":0},boss,expected=409)
    call(accounts,"/accounts/"+users["cliente"]+"/access","PUT",{"role":"Jefatura","scope":site},admin,expected=400)
    call(accounts,"/accounts/"+users["cliente"]+"/access","PUT",{"role":"Cliente","scope":""},admin,expected=400)
    call(accounts,"/accounts/"+users["tecnico"]+"/access","PUT",{"role":"Técnico","scope":str(uuid.uuid4())},admin)
    invalid_tech=login("tecnico")
    call(field,"/field/orders",token=invalid_tech,expected=403)
    call(accounts,"/accounts/"+users["tecnico"]+"/access","PUT",{"role":"Técnico","scope":site},admin)
    wrong_kind_tech=login("tecnico")
    call(field,"/field/orders",token=wrong_kind_tech,expected=403)
    call(accounts,"/accounts/"+users["tecnico"]+"/access","PUT",{"role":"Técnico","scope":technician},admin)
    call(accounts,"/accounts/"+users["cliente"]+"/access","PUT",{"role":"Cliente","scope":inactive_site},admin)
    inactive_client=login("cliente")
    call(field,"/field/orders",token=inactive_client,expected=403)
    assign("tecnico","Técnico",technician)
    assign("cliente","Cliente",site)
    tech,client,other=map(login,["tecnico","cliente","ajeno"])
    call(accounts,"/accounts/me","PATCH",{"name":"Técnico de prueba"},tech)
    call(accounts,"/accounts",token=other,expected=403)
    plan={"site":site,"technician":technician,"scheduled":"2026-12-01","latitude":-33.45,"longitude":-70.65,"slaHours":24}
    order={"clientOrderId":str(uuid.uuid4()),"site":"sites","address":"Calle de prueba 123","technician":"technicians",
      "equipment":"Unidad exterior renombrada","priority":"Alta","type":"Preventiva","problem":"Visita de prueba","stage":"ASSIGNED","evidenceCount":0}
    def write(revision,body,photos=None):
        return {"operation":str(uuid.uuid4()),"revision":revision,"plan":plan,"order":body,"photos":photos or []}
    create=write(0,order)
    with ThreadPoolExecutor(max_workers=2) as pool:
        created=list(pool.map(lambda _:call(field,"/field/orders","POST",create,boss),range(2)))
    record=created[0]
    ident=record["order"]["id"]
    assert all(item["order"]["id"]==ident for item in created)
    assert len(call(field,"/field/orders",token=boss))==1
    call(field,"/field/orders","POST",{**create,"order":{**order,"problem":"Otro motivo incompatible"}},boss,expected=409)
    race_op=str(uuid.uuid4())
    race_requests=[
        {**write(0,{**order,"clientOrderId":str(uuid.uuid4()),"problem":"Motivo carrera alfa"}),"operation":race_op},
        {**write(0,{**order,"clientOrderId":str(uuid.uuid4()),"problem":"Motivo carrera beta"}),"operation":race_op},
    ]
    with ThreadPoolExecutor(max_workers=2) as pool:
        race_results=list(pool.map(lambda body:call(field,"/field/orders","POST",body,boss,expected=None),race_requests))
    assert sorted(status for status,_ in race_results)==[200,409], race_results
    winner = next(body for status,body in race_results if status==200)
    race_ident=winner["order"]["id"]
    loser_request = next(body for status,body in zip([status for status,_ in race_results], race_requests) if status == 409)
    assert winner is not None and loser_request is not None
    call(field,"/field/orders","POST",loser_request,boss,expected=409)
    assign("ajeno","Jefatura")
    second_boss=login("ajeno")
    call(field,"/field/orders","POST",create,second_boss,expected=409)
    assign("ajeno","Cliente",other_site)
    other=login("ajeno")
    path="/field/orders/"+str(ident)
    assert len(call(field,"/field/orders",token=tech))==2
    assert call(field,"/field/orders",token=other)==[]
    call(field,path+"?revision=1","DELETE",token=tech,expected=403)
    completed=[]
    def step(token,photos=None,**changes):
        nonlocal record
        request=write(record["revision"],{**record["order"],**changes},photos)
        with ThreadPoolExecutor(max_workers=2) as pool:
            results=list(pool.map(lambda _:call(field,path,"PUT",request,token),range(2)))
        record=results[0]
        assert all(item["revision"]==record["revision"] and item["order"]["stage"]==record["order"]["stage"] for item in results)
        completed.append((token,request,record))
        replayed=call(field,path,"PUT",request,token)
        assert replayed["revision"]==record["revision"] and replayed["order"]["stage"]==record["order"]["stage"]
        call(field,path,"PUT",{**request,"order":{**request["order"],"problem":"Solicitud incompatible"}},token,expected=409)
    step(tech,stage="ACCEPTED")
    assign("ajeno","Jefatura")
    second_boss=login("ajeno")
    call(field,path,"PUT",completed[-1][1],second_boss,expected=409)
    assign("ajeno","Cliente",other_site)
    other=login("ajeno")
    step(tech,stage="ACTIVE",arrival=1000)
    image=b"evidencia ficticia"
    digest=hashlib.sha256(image).hexdigest()
    call(field,path+"/photos/"+digest,"PUT",image,tech)
    step(tech,[digest],stage="DONE",departure=2000,diagnosis="Revisión del equipo",work="Limpieza del filtro",evidenceCount=1)
    assert call(field,path+"/photos/"+digest,token=client)==image
    call(field,path+"/photos/"+digest,token=other,expected=404)
    step(client,[digest],customer="Local de prueba",customerConfirmed=True)
    step(boss,[digest],stage="CLOSED")
    old_token,old_request,old_result=completed[0]
    replayed_old=call(field,path,"PUT",old_request,old_token)
    assert replayed_old["revision"]==old_result["revision"] and replayed_old["order"]["stage"]==old_result["order"]["stage"]
    assert call(field,path+"/history",token=client)[-1]["name"]=="jefe prueba"
    call(field,"/field/equipment/"+eq,"PUT",{"id":eq,"site":site,"name":"Unidad renombrada tras cierre","location":"Azotea","active":True,"lastService":0},boss)
    renamed_equipment=next(item for item in call(field,"/field/equipment?site="+site,token=boss) if item["id"]==eq)
    assert renamed_equipment["lastService"]==2000
    second_order={**order,"clientOrderId":str(uuid.uuid4()),"equipment":"Unidad renombrada tras cierre"}
    second_visit=call(field,"/field/orders","POST",write(0,second_order),boss)
    other_path="/field/orders/"+str(second_visit["order"]["id"])
    call(field,other_path,"PUT",old_request,tech,expected=409)
    call(field,other_path+"?revision=1","DELETE",token=boss)
    call(field,path+"?revision="+str(record["revision"]),"DELETE",token=boss)
    call(field,"/field/orders/"+str(race_ident)+"?revision=1","DELETE",token=boss)
    assert call(field,"/field/orders",token=client)==[]
    print("OK: cuentas, recuperación, permisos, catálogos, visita, reintentos, evidencia, conformidad, cierre y eliminación.")

def main():
    ap,fp=port(),port()
    accounts,field=f"http://127.0.0.1:{ap}",f"http://127.0.0.1:{fp}"
    password=secrets.token_urlsafe(24)
    java=Path(os.environ["JAVA_HOME"])/"bin"/("java.exe" if os.name=="nt" else "java")
    with tempfile.TemporaryDirectory() as folder, ExitStack() as stack:
        for module,p in [("cuentas",ap),("acis-microservicio",fp)]:
            jar=next((ROOT/module/"target").glob("*.jar"))
            log=stack.enter_context(open(Path(folder)/(module+".log"),"w+"))
            env=dict(os.environ,SERVER_PORT=str(p),PORT=str(p),ACIS_ADMIN_EMAIL="admin@example.invalid",ACIS_ADMIN_PASSWORD=password,
                     ACIS_ACCOUNTS_URL=accounts,ACIS_ACCOUNTS_DB="jdbc:h2:mem:accounts",ACIS_DB_URL="jdbc:h2:mem:orders")
            proc=subprocess.Popen([str(java),"-jar",str(jar)],cwd=folder,env=env,stdout=log,stderr=subprocess.STDOUT)
            def stop(proc=proc):
                proc.terminate()
                proc.wait(timeout=20)
            stack.callback(stop)
            for _ in range(180):
                if proc.poll() is not None:
                    log.seek(0)
                    raise RuntimeError(log.read()[-2000:])
                try:
                    with socket.create_connection(("127.0.0.1",p),timeout=0.3): break
                except OSError: time.sleep(0.3)
            else: raise RuntimeError("El servicio no inició")
        run(accounts,field,password)
if __name__=="__main__":
    main()

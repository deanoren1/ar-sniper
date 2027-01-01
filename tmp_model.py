import tflite,numpy as np,collections
b=open('m.tflite','rb').read(); m=tflite.Model.GetRootAs(b,0)
print('sub',m.SubgraphsLength(),'buf',m.BuffersLength(),'ver',m.Version(),'meta',[ (m.Metadata(i).Name(),m.Metadata(i).Buffer()) for i in range(m.MetadataLength())],'sig',m.SignatureDefsLength())
g=m.Subgraphs(0)
T=[g.Tensors(i) for i in range(g.TensorsLength())]
names={v:k for k,v in vars(tflite.BuiltinOperator).items() if isinstance(v,int)}
tn={v:k for k,v in vars(tflite.TensorType).items() if isinstance(v,int)}
print('in',[(T[i].Name(),T[i].ShapeAsNumpy()) for i in g.InputsAsNumpy()]); print('out',[(i,T[i].Name(),T[i].ShapeAsNumpy()) for i in g.OutputsAsNumpy()])
ops=[g.Operators(i) for i in range(g.OperatorsLength())]
code=lambda o:names[max(m.OperatorCodes(o.OpcodeIndex()).BuiltinCode(),m.OperatorCodes(o.OpcodeIndex()).DeprecatedBuiltinCode())]
print(len(ops),collections.Counter(code(o) for o in ops))
sz=collections.Counter()
L=[]
for i,t in enumerate(T):
    n=m.Buffers(t.Buffer()).DataLength()
    sz[tn[t.Type()]]+=n; L.append((n,i,tn[t.Type()],list(t.ShapeAsNumpy()) if t.ShapeLength() else [],t.Name().decode()[-90:]))
print(sz); [print(x) for x in sorted(L)[::-1][:45]]
prod={}
for k,o in enumerate(ops):
    for t in o.OutputsAsNumpy(): prod[t]=k
def need(outs):
    S=set();st=list(outs)
    while st:
        t=st.pop()
        if t in prod and prod[t] not in S:
            S.add(prod[t]); st+=[x for x in ops[prod[t]].InputsAsNumpy() if x>=0]
    return S
O=list(g.OutputsAsNumpy())
for name,outs in (('all',O),('depth+seg',[O[0],O[2]]),('depth',[O[0]]),('normal',[O[1]]),('seg',[O[2]])):
    S=need(outs); ts={x for k in S for x in ops[k].InputsAsNumpy() if x>=0}
    bs={T[x].Buffer() for x in ts}
    fl=0
    for k in S:
        o=ops[k]; c=code(o)
        if c=='CONV_2D':
            w=T[o.Inputs(1)].ShapeAsNumpy(); y=T[o.Outputs(0)].ShapeAsNumpy(); fl+=int(np.prod(w))*int(y[1]*y[2])
        if c=='FULLY_CONNECTED':
            w=T[o.Inputs(1)].ShapeAsNumpy(); y=T[o.Outputs(0)].ShapeAsNumpy(); fl+=int(np.prod(w))*int(np.prod(y[:-1]))
        if c=='TRANSPOSE_CONV':
            w=T[o.Inputs(1)].ShapeAsNumpy(); y=T[o.Inputs(2)].ShapeAsNumpy(); fl+=int(np.prod(w))*int(y[1]*y[2])
    print(name,len(S),'MB',sum(m.Buffers(x).DataLength() for x in bs)/1e6,'GMAC',fl/1e9)

#include <math.h>
// tris: n*3*(x,y,invz, r,g,b(or u,v,0), nx,ny,nz ) ; tex optional
void ras(int n,const float*T,int W,int H,float*zb,float*col,float*nor,const unsigned char*tex,int tw,int th){
 for(int i=0;i<n;i++){const float*a=T+i*27,*b=a+9,*c=a+18; float A=(b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0]); if(fabsf(A)<1e-6)continue; if(a[2]<=0||b[2]<=0||c[2]<=0)continue;
  int x0=fmaxf(0,floorf(fminf(a[0],fminf(b[0],c[0])))),x1=fminf(W-1,ceilf(fmaxf(a[0],fmaxf(b[0],c[0])))),y0=fmaxf(0,floorf(fminf(a[1],fminf(b[1],c[1])))),y1=fminf(H-1,ceilf(fmaxf(a[1],fmaxf(b[1],c[1]))));
  for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){float px=x+.5f,py=y+.5f; float w0=((b[0]-px)*(c[1]-py)-(b[1]-py)*(c[0]-px))/A,w1=((c[0]-px)*(a[1]-py)-(c[1]-py)*(a[0]-px))/A,w2=1-w0-w1; if(w0<0||w1<0||w2<0)continue;
   float iz=w0*a[2]+w1*b[2]+w2*c[2]; int k=y*W+x; if(iz<=zb[k])continue; zb[k]=iz; float v[6]; for(int j=0;j<6;j++)v[j]=(w0*a[2]*a[3+j]+w1*b[2]*b[3+j]+w2*c[2]*c[3+j])/iz;
   if(tex){int u=((int)(v[0]*tw)%tw+tw)%tw,q=((int)(v[1]*th)%th+th)%th; for(int j=0;j<3;j++)col[k*3+j]=tex[(q*tw+u)*3+j];} else for(int j=0;j<3;j++)col[k*3+j]=v[j];
   for(int j=0;j<3;j++)nor[k*3+j]=v[3+j];}}}

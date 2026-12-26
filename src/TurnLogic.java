package com.zeekrview.parked;
import java.util.ArrayDeque;

/** The sampler supplies atomic pairs off the UI thread. A stale pair always hides the video. */
final class TurnLogic {
    static final int HOLD=800, TTL=500;
    private int pending,shown;
    private long lastOn=-1,stamp=-1,blockUntil=-1;
    private boolean armed;
    private int raw=-1;
    private String why="等待首次读取",trail="",lastError="";
    private int success,total,changes;
    private final ArrayDeque<String> edges=new ArrayDeque<>();
    synchronized void sample(int l,int r,long at,String err){
        if(at<stamp)return;
        if(stamp<0||at-stamp>TTL){shown=pending=0;armed=false;}
        stamp=at;total++;
        int v=(l==0||l==1)&&(r==0||r==1)&&err.isEmpty()?l+2*r:-1;
        if(v<0){
            pending=shown=0;armed=false;raw=-1;
            lastError=why=err.isEmpty()?"无效值 "+l+"/"+r:err;
            return;
        }
        success++;
        if(v!=raw){
            if(raw>=0)changes++;
            if(edges.size()==10)edges.removeFirst();
            edges.addLast(l+"/"+r);
            if(v!=0){
                String s=v==1?"左":v==2?"右":"双";
                if(!trail.endsWith(s))trail=(trail.length()>=6?trail.substring(1):trail)+s;
            }
        }
        raw=v;
        if(v==3){blockUntil=at+1100;pending=shown=0;}
        if(v==0){armed=true;pending=0;if(at-lastOn>=HOLD)shown=0;}
        if(at<blockUntil){shown=pending=0;why="双闪保护";return;}
        if(!armed){why="请先关灯";return;}
        if(v!=0){
            if(shown!=v)shown=pending==v?v:0;
            pending=v;lastOn=at;
        }
        why=shown==0?(v==0?"等待打灯":"确认方向"):Policy.SIDE[shown]+(v==0?" · 间歇保持":" · 亮灯");
    }
    synchronized int decision(long now){
        if(stamp<0||now<stamp||now-stamp>TTL||raw<0)return -1;
        if(now<blockUntil||!armed||raw==0&&now-lastOn>=HOLD)return 0;
        return shown;
    }
    synchronized String state(long now){
        if(stamp>=0&&now-stamp>TTL&&raw>=0)return "灯态超时 "+(now-stamp)+" ms";
        return (raw<0?"":(raw&1)+"/"+(raw>>1)+"   ·   ")+why;
    }
    synchronized String counts(){
        return "成功 "+success+" / "+total+"    变化 "+changes+"    顺序 "+(trail.isEmpty()?"—":trail);
    }
    synchronized String history(){return String.join(" → ",edges);}
    synchronized String error(){return lastError;}
}

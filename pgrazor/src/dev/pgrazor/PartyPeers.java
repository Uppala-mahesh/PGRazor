package dev.pgrazor;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class PartyPeers {
    static final int PORT=48261,INTERVAL=2000,EXPIRE=INTERVAL*3,MAX=4;
    private static final int CAP=64;
    private static final String PREFIX="PGR-PARTY/1 ";
    private final TreeMap<String,Long> peers=new TreeMap<>();
    final String self=UUID.randomUUID().toString().replace("-","");
    byte[] beacon(){return (PREFIX+self).getBytes(StandardCharsets.US_ASCII);}
    void accept(byte[] bytes,int length,long now){
        if(length!=PREFIX.length()+32||length>bytes.length)return;
        String body=new String(bytes,0,length,StandardCharsets.US_ASCII);
        if(!body.startsWith(PREFIX))return;
        String id=body.substring(PREFIX.length());
        if(!id.equals(self)&&id.matches("[0-9a-f]{32}")&&(peers.size()<CAP||peers.containsKey(id)))peers.put(id,now);
    }
    List<String> group(long now){
        peers.values().removeIf(t->now-t>=EXPIRE||t>now);
        TreeSet<String> ids=new TreeSet<>(peers.keySet());
        ids.add(self);
        ArrayList<String> sorted=new ArrayList<>(ids);
        int pos=sorted.indexOf(self);
        for(int i=0;i<sorted.size();){
            int remaining=sorted.size()-i;
            int end=i+(remaining==MAX+1?MAX-1:Math.min(MAX,remaining));
            if(pos<end)return sorted.subList(i,end);
            i=end;
        }
        throw new IllegalStateException();
    }
    String status(long now){
        List<String> group=group(now);
        String me=self.substring(0,6);
        if(group.size()==1)return "Looking for players on this Wi-Fi · "+me;
        StringBuilder text=new StringBuilder("Suggested group · ").append(group.size()).append("/").append(MAX)
            .append(self.equals(group.get(0))?" · you host":" · host "+group.get(0).substring(0,6));
        for(String id:group)text.append("\n").append(id.substring(0,6)).append(id.equals(self)?" · you":"").append(id.equals(group.get(0))?" · host":"");
        return text.toString();
    }
    static InterfaceAddress wifi()throws SocketException{
        Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
        while(all!=null&&all.hasMoreElements()){
            NetworkInterface n=all.nextElement();
            if(!n.getName().startsWith("wlan")||!n.isUp()||n.isLoopback())continue;
            for(InterfaceAddress a:n.getInterfaceAddresses())
                if(a.getAddress().isSiteLocalAddress()&&a.getBroadcast()!=null)return a;
        }
        return null;
    }
    static boolean sameSubnet(InterfaceAddress local,InetAddress from){
        byte[] a=local.getAddress().getAddress(),b=from.getAddress();
        int prefix=local.getNetworkPrefixLength();
        if(a.length!=4||b.length!=4||prefix<1||prefix>30)return false;
        for(int i=0;i<prefix;i++)if(((a[i/8]^b[i/8])&(128>>(i%8)))!=0)return false;
        return true;
    }
}

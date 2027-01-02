package dev.pgrazor;

import java.net.*;
import java.util.*;

public final class PartyPeersTest {
    public static void main(String[] args)throws Exception{
        PartyInvite invite=new PartyInvite("012 345 678",-33.456789,145.001);
        PartyInvite restored=PartyInvite.parse(invite.message().replace("\n","\r\n"));
        if(restored==null||!restored.code.equals("012345678")||restored.lat!=invite.lat||restored.lon!=invite.lon)
            throw new AssertionError("share round trip");
        if(PartyInvite.parse(invite.message()+" extra")!=null||PartyInvite.parse("123456789")!=null
                ||PartyInvite.parse(invite.message().replace("145.001000","999.001000"))!=null)
            throw new AssertionError("invalid clipboard");
        for(String bad:new String[]{"000000000","1234","1234567890","12A456789"}){
            try{new PartyInvite(bad,10,11);throw new AssertionError("invalid code");}
            catch(IllegalArgumentException expected){}
        }
        for(int n=2;n<=13;n++){
            PartyPeers[] p=new PartyPeers[n];
            for(int i=0;i<n;i++)p[i]=new PartyPeers();
            Map<String,PartyPeers> devices=new HashMap<>();
            for(PartyPeers receiver:p){
                devices.put(receiver.self,receiver);
                for(PartyPeers sender:p){
                    byte[] data=sender.beacon();
                    receiver.accept(data,data.length,1);
                    receiver.accept(data,data.length,2);
                }
            }
            for(PartyPeers device:p){
                List<String> group=device.group(3);
                if(group.size()<2||group.size()>4||!group.contains(device.self))throw new AssertionError("group size");
                for(String id:group)if(!group.equals(devices.get(id).group(3)))throw new AssertionError("split host");
            }
            for(PartyPeers device:p)if(device.group(2+PartyPeers.EXPIRE).size()!=1)throw new AssertionError("stale");
        }
        PartyPeers a=new PartyPeers(),b=new PartyPeers();
        byte[] msg=b.beacon();
        a.accept(msg,msg.length-1,1);
        a.accept(new byte[msg.length],msg.length,1);
        if(a.group(1).size()!=1)throw new AssertionError("malformed");
        InetAddress loop=InetAddress.getLoopbackAddress();
        try(DatagramSocket receiver=new DatagramSocket(0,loop);DatagramSocket sender=new DatagramSocket(0,loop)){
            receiver.setSoTimeout(2000);
            sender.send(new DatagramPacket(msg,msg.length,loop,receiver.getLocalPort()));
            DatagramPacket packet=new DatagramPacket(new byte[64],64);
            receiver.receive(packet);
            a.accept(packet.getData(),packet.getLength(),2);
            if(!a.group(3).contains(b.self))throw new AssertionError("UDP delivery");
        }
    }
}

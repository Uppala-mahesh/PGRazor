package dev.pgrazor;

import java.util.Locale;

final class PartyInvite {
    static final long LIFE=300000;
    final String code;
    final double lat,lon;
    PartyInvite(String input,double lat,double lon){
        String digits=input.replace(" ","").replace("-","");
        if(!digits.matches("[0-9]{9}")||digits.equals("000000000"))
            throw new IllegalArgumentException("Enter the nine digits from your Party Play invite.");
        if(!(Math.abs(lat)<=90&&Math.abs(lon)<=180)||lat==0&&lon==0)
            throw new IllegalArgumentException("Wait for a valid map location.");
        code=digits;this.lat=lat;this.lon=lon;
    }
    static PartyInvite parse(String message){
        if(message==null||message.length()>512)return null;
        String[] lines=message.trim().split("\\r?\\n");
        if(lines.length!=4||!"Pokémon GO Party Play".equals(lines[0])||!lines[1].matches("Code [0-9]{9}")
                ||!lines[2].startsWith("Host location ")||!"Join near the host in Social → Party Play.".equals(lines[3]))return null;
        String[] point=lines[2].substring("Host location ".length()).split(", ",-1);
        if(point.length!=2)return null;
        try{
            PartyInvite invite=new PartyInvite(lines[1].substring(5),Double.parseDouble(point[0]),Double.parseDouble(point[1]));
            return invite.message().equals(String.join("\n",lines))?invite:null;
        }catch(IllegalArgumentException invalid){return null;}
    }
    String label(){
        return code.substring(0,3)+" "+code.substring(3,6)+" "+code.substring(6)+" · "
            +String.format(Locale.US,"%.6f, %.6f",lat,lon);
    }
    String message(){
        return "Pokémon GO Party Play\nCode "+code+"\nHost location "
            +String.format(Locale.US,"%.6f, %.6f",lat,lon)+"\nJoin near the host in Social → Party Play.";
    }
}

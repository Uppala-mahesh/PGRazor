package dev.pgrazor;
import java.nio.file.*;
import java.util.*;
public class GpxCheck {
 public static void main(String[] args)throws Exception{
  int total=0;
  for(String file:args){
   Path path=Paths.get(file);String text=Files.readString(path);
   FavoritesImport.Result parsed=FavoritesImport.parse(text);
   Set<String> seen=new HashSet<>();
   for(FavoritesImport.Row r:parsed.rows)seen.add(r.name.toLowerCase(Locale.ROOT));
   System.out.println(path.getFileName()+" -> "+parsed.rows.size()+" points, "+seen.size()+" distinct names, "+parsed.skipped+" rejected");
   total+=parsed.rows.size();
  }
  System.out.println("Total "+total+" points");
  if(total!=1130)throw new AssertionError("expected 1130");
 }
}

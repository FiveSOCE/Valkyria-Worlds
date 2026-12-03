package com.valkyria.worlds;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class WorldsPlugin extends JavaPlugin implements Listener {
 private Path home;
 private boolean locked;
 private String preview;
 @Override public void onEnable(){
  saveDefaultConfig();home=getDataFolder().toPath();
  locked=Files.exists(home.resolve("restore.properties"))||Files.exists(home.resolve("reset-request.txt"));
  Bukkit.getPluginManager().registerEvents(this,this);
  if(locked)getLogger().warning("World restore pending; player access blocked.");
 }
 @EventHandler(priority=EventPriority.HIGHEST)
 public void login(PlayerLoginEvent e){if(locked)e.disallow(PlayerLoginEvent.Result.KICK_OTHER,"World restoration maintenance.");}
 private List<String> targets(){
  List<String> n=getConfig().getStringList("worlds");
  if(n.isEmpty()||new HashSet<>(n).size()!=n.size())throw new IllegalArgumentException("Configure unique seasonal world names first");
  String primary=Bukkit.getWorlds().getFirst().getName();
  for(String s:n){
   if(!s.matches("[A-Za-z0-9_-]{1,64}")||s.equalsIgnoreCase(primary)||Set.of("world","world_nether","world_the_end","plugins","config","logs","libraries","versions","cache","backups").contains(s.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Protected or invalid world: "+s);
   World w=Bukkit.getWorld(s);
   if(w==null||!w.getWorldFolder().toPath().toAbsolutePath().normalize().equals(Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize().resolve(s)))throw new IllegalArgumentException("Expected loaded standalone world directory: "+s);
  }
  return n;
 }
 private String selected(){
  String t=getConfig().getString("active-template","");
  if(!t.matches("[A-Za-z0-9_-]{1,64}"))throw new IllegalArgumentException("Invalid template");
  return t;
 }
 @Override public boolean onCommand(CommandSender s,Command c,String label,String[] a){
  if(!s.hasPermission("valkyriaworlds.admin"))return true;
  try{
   if(a.length==0){s.sendMessage("/vworlds template list|info|select|create|verify | reset preview|confirm | status | reload");return true;}
   switch(a[0]){
    case "status" -> s.sendMessage("Selected: "+selected()+" | maintenance: "+locked+" | targets: "+getConfig().getStringList("worlds"));
    case "reload" -> {if(locked)throw new IllegalStateException("Restore pending");reloadConfig();preview=null;s.sendMessage("Configuration reloaded.");}
    case "template" -> {
     if(a.length<2)return false;
     switch(a[1]){
      case "list" -> {Path p=home.resolve("templates");if(Files.isDirectory(p))try(var stream=Files.list(p)){s.sendMessage(stream.filter(x->Files.isRegularFile(x.resolve("manifest.properties"))).map(x->x.getFileName().toString()).sorted().toList().toString());}else s.sendMessage("No templates.");}
      case "select" -> {if(locked||a.length!=3||!a[2].matches("[A-Za-z0-9_-]{1,64}")||!Files.isRegularFile(home.resolve("templates").resolve(a[2]).resolve("manifest.properties")))throw new IllegalArgumentException("Invalid template or maintenance active");getConfig().set("active-template",a[2]);saveConfig();preview=null;s.sendMessage("Selected "+a[2]);}
      case "info" -> {if(a.length!=3||!a[2].matches("[A-Za-z0-9_-]{1,64}"))return false;s.sendMessage("Template "+a[2]+": "+(Files.isRegularFile(home.resolve("templates").resolve(a[2]).resolve("manifest.properties"))?"registered":"not found"));}
      case "create","verify" -> {if(!(s instanceof ConsoleCommandSender)||locked||a.length!=3||!a[2].matches("[A-Za-z0-9_-]{1,64}"))throw new IllegalArgumentException("Use console with valid template name");Files.write(home.resolve("world-targets.txt"),targets());s.sendMessage("Stop server using guarded launcher; run offline helper "+(a[1].equals("create")?"capture":"verify")+" "+a[2]);}
      default -> s.sendMessage("Unknown template operation.");
     }
    }
    case "reset" -> {
     if(a.length!=2)return false;
     if(!(s instanceof ConsoleCommandSender))throw new IllegalArgumentException("Console only");
     if(locked)throw new IllegalStateException("Restore already pending");
     List<String> n=targets();String t=selected();
     if(!Files.isRegularFile(home.resolve("templates").resolve(t).resolve("manifest.properties")))throw new IllegalArgumentException("Template missing");
     String plan=t+":"+String.join(",",n);
     if(a[1].equals("preview")){preview=plan;s.sendMessage("Restore "+t+" to "+n+". Offline helper will verify all files.");}
     else if(a[1].equals("confirm")){
      if(!plan.equals(preview))throw new IllegalArgumentException("Run fresh preview");
      if(!Bukkit.getOnlinePlayers().isEmpty())throw new IllegalStateException("All players must disconnect first");
      Files.write(home.resolve("world-targets.txt"),n);
      Files.writeString(home.resolve("reset-request.txt"),t+"\n",StandardOpenOption.CREATE_NEW);
      locked=true;preview=null;s.sendMessage("Reset staged. Stopping server; run guarded offline restore before restart.");Bukkit.shutdown();
     }else return false;
    }
    default -> s.sendMessage("Unknown command.");
   }
  }catch(Exception e){s.sendMessage("ValkyriaWorlds: "+e.getMessage());}
  return true;
 }
}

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
  locked=Files.exists(home.resolve("restore.properties"))||Files.exists(home.resolve("reset-request.txt"))||Files.exists(home.resolve("season-request.properties"));
  Bukkit.getPluginManager().registerEvents(this,this);
  if(locked)getLogger().warning("World restore pending; player access blocked.");
 }
 @EventHandler(priority=EventPriority.HIGHEST)
 public void login(PlayerLoginEvent e){if(locked)e.disallow(PlayerLoginEvent.Result.KICK_OTHER,"World restoration maintenance.");}
 private List<String> targets(){
  List<String> n=getConfig().getStringList("worlds");
  if(n.isEmpty()||new HashSet<>(n).size()!=n.size())throw new IllegalArgumentException("Configure unique seasonal world names first");
  Set<String> protectedNames=new HashSet<>();
  for(String name:getConfig().getStringList("protected-worlds"))protectedNames.add(name.toLowerCase(Locale.ROOT));
  for(String s:n){
   if(!s.matches("[A-Za-z0-9_-]{1,64}")||protectedNames.contains(s.toLowerCase(Locale.ROOT))||Set.of("plugins","config","logs","libraries","versions","cache","backups").contains(s.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Protected or invalid world: "+s);
   Path base=Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize().resolve(s);
   Path dimensions=base.resolve("dimensions");
   if(Files.isDirectory(dimensions)){
    validateNested(base,protectedNames);
   }else{
    World w=Bukkit.getWorld(s);
    if(w==null||!w.getWorldFolder().toPath().toAbsolutePath().normalize().equals(base))throw new IllegalArgumentException("Expected loaded standalone world directory: "+s);
   }
  }
  return n;
 }
 private void validateNested(Path base,Set<String> protectedNames){
  if(!Files.isRegularFile(base.resolve("level.dat")))throw new IllegalArgumentException("Missing level.dat: "+base);
  Set<Path> expected=new HashSet<>();
  for(String dim:List.of("overworld","the_nether","the_end")){
   Path path=base.resolve("dimensions/minecraft").resolve(dim);
   if(!Files.isDirectory(path))throw new IllegalArgumentException("Missing dimension: "+path);
   expected.add(path);
  }
  Set<Path> loaded=new HashSet<>();
  for(World w:Bukkit.getWorlds()){
   Path folder=w.getWorldFolder().toPath().toAbsolutePath().normalize();
   if(folder.startsWith(base)){
    if(protectedNames.contains(w.getName().toLowerCase(Locale.ROOT))||protectedNames.contains(w.getKey().toString().toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Protected dimension in selected level: "+w.getName());
    if(!expected.contains(folder))throw new IllegalArgumentException("Unexpected loaded dimension: "+folder);
    loaded.add(folder);
   }
  }
  if(!loaded.equals(expected))throw new IllegalArgumentException("Expected all three loaded dimensions under "+base+"; found "+loaded);
  try{OfflineWorlds.checkNested(base);}catch(java.io.IOException e){throw new IllegalArgumentException(e.getMessage(),e);}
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

 private static final Set<String> SEASON_TARGETS=Set.of("OVERWORLD","NETHER","END");
 private Properties receipt()throws Exception{
  Properties p=new Properties();Path f=home.resolve("season-receipt.properties");
  if(Files.exists(f))try(var in=Files.newInputStream(f)){p.load(in);}return p;
 }
 public void validateSeasonReset(String target,String season)throws Exception{
  if(!Bukkit.isPrimaryThread()||!Bukkit.getOnlinePlayers().isEmpty()||!SEASON_TARGETS.contains(target)||season==null||!season.matches("[A-Za-z0-9_-]{1,48}"))throw new IllegalStateException("Invalid world reset");
  List<String> n=targets();
  Path container=Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
  for(World.Environment env:List.of(World.Environment.NORMAL,World.Environment.NETHER,World.Environment.THE_END))
   if(Bukkit.getWorlds().stream().noneMatch(w->w.getEnvironment()==env&&n.stream().anyMatch(name->w.getWorldFolder().toPath().toAbsolutePath().normalize().startsWith(container.resolve(name)))))throw new IllegalStateException("Missing explicitly selected seasonal dimension "+env);
  if(!Files.isRegularFile(home.resolve("templates").resolve(selected()).resolve("manifest.properties")))throw new IllegalStateException("Template missing");
  if(locked)throw new IllegalStateException("Resolve outstanding world restore first");
 }
 public boolean seasonRestoreComplete(String season)throws Exception{
  Properties r=receipt();
  return !locked&&season.equals(r.getProperty("season"))&&selected().equals(r.getProperty("template"))&&new HashSet<>(targets()).equals(new HashSet<>(Arrays.asList(r.getProperty("worlds","").split(","))));
 }
 public void requestSeasonRestore(String season)throws Exception{
  validateSeasonReset("OVERWORLD",season);
  if(seasonRestoreComplete(season))return;
  Files.write(home.resolve("world-targets.txt"),targets());
  Properties request=new Properties();request.setProperty("season",season);request.setProperty("template",selected());request.setProperty("worlds",String.join(",",targets()));
  OfflineWorlds.store(home.resolve("season-request.properties"),request);
  locked=true;
  Bukkit.getScheduler().runTask(this,Bukkit::shutdown);
 }
 public void resetSeasonData(String target,String season)throws Exception{
  validateSeasonReset(target,season);
  if(!seasonRestoreComplete(season))throw new IllegalStateException("Offline world restoration required");
 }
}

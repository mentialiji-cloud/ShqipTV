package com.shqiptv.lite;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class Catalog {
    static final class Item {
        final String id, name, group, type, url, extension;
        Item(String id,String name,String group,String type,String url,String extension) {
            this.id=id; this.name=name; this.group=group; this.type=type; this.url=url; this.extension=extension;
        }
        JSONObject json() throws JSONException { return new JSONObject().put("id",id).put("name",name).put("group",group).put("type",type).put("url",url).put("ext",extension); }
        static Item from(JSONObject j) { return new Item(j.optString("id"),j.optString("name"),j.optString("group"),j.optString("type"),j.optString("url"),j.optString("ext")); }
        public String toString(){ return name; }
    }
    static final class Group {
        final String id,name;
        Group(String id,String name){this.id=id;this.name=name;}
        public String toString(){return name;}
    }
    final String server,user,pass,m3u;
    private List<Item> playlist;
    private final Map<String,List<Group>> groups = new HashMap<>();
    private final LinkedHashMap<String,List<Item>> cache = new LinkedHashMap<>(16,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<String,List<Item>> e){return size()>10;}
    };
    Catalog(String server,String user,String pass,String m3u) {
        this.server=server.trim().replaceAll("/+$",""); this.user=user; this.pass=pass; this.m3u=m3u.trim();
    }
    boolean isM3u(){return !m3u.isEmpty();}
    static String enc(String s){try{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}catch(Exception e){throw new IllegalArgumentException(e);}}
    String api(String action,String extra){return server+"/player_api.php?username="+enc(user)+"&password="+enc(pass)+(action.isEmpty()?"":"&action="+action)+extra;}
    private static HttpURLConnection connect(String address) throws Exception {
        URL u=new URL(address); if(!u.getProtocol().equals("http")&&!u.getProtocol().equals("https")) throw new IOException("Use an HTTP or HTTPS URL");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent","ShqipTVLite/1.0");
        if(c.getResponseCode()!=200){int status=c.getResponseCode();c.disconnect();throw new IOException("Provider returned HTTP "+status);}
        return c;
    }
    private static String read(String address) throws Exception {
        HttpURLConnection c=connect(address);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
            StringBuilder b=new StringBuilder(); char[] chunk=new char[16384]; int n;
            while((n=r.read(chunk))!=-1){b.append(chunk,0,n); if(b.length()>40_000_000)throw new IOException("Catalog is too large");}
            return b.toString();
        } finally {c.disconnect();}
    }
    synchronized void validate() throws Exception {
        if(isM3u()){loadPlaylist(); if(playlist.isEmpty())throw new IOException("No playable entries found");}
        else {
            JSONObject j=new JSONObject(read(api("",""))).optJSONObject("user_info");
            if(j==null||(!j.optString("auth").equals("1")&&!j.optString("status").equalsIgnoreCase("Active")))throw new IOException("Login rejected by provider");
        }
    }
    private void loadPlaylist() throws Exception {
        if(playlist!=null)return;
        ArrayList<Item> items=new ArrayList<>();
        Pattern groupPat=Pattern.compile("group-title=\"([^\"]*)\"",Pattern.CASE_INSENSITIVE);
        HttpURLConnection c=connect(m3u);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
            String line; String name=null,group="Other"; 
            while((line=r.readLine())!=null){
                line=line.trim();
                if(line.startsWith("#EXTINF")){
                    int comma=line.indexOf(','); boolean quote=false;
                    for(int i=0;i<line.length();i++){char ch=line.charAt(i);if(ch=='"')quote=!quote;else if(ch==','&&!quote){comma=i;break;}}
                    name=comma<0?"Channel":line.substring(comma+1).trim();
                    Matcher m=groupPat.matcher(line);group=m.find()?m.group(1):"Other";
                    if(group.isEmpty())group="Other";
                } else if(name!=null&&!line.startsWith("#")&&!line.isEmpty()){
                    if(line.startsWith("http://")||line.startsWith("https://"))items.add(new Item(Integer.toString(items.size()),name,group,"live",line,""));
                    name=null;
                    if(items.size()>250000)throw new IOException("Playlist exceeds 250,000 entries");
                }
            }
        }finally{c.disconnect();}
        playlist=items;
    }
    synchronized List<Group> groups(String kind) throws Exception {
        if(groups.containsKey(kind))return groups.get(kind);
        ArrayList<Group> result=new ArrayList<>();
        if(isM3u()){
            if(kind.equals("live")){loadPlaylist(); Set<String> names=new LinkedHashSet<>(); for(Item i:playlist)names.add(i.group);for(String g:names)result.add(new Group(g,g));}
        }else{
            String k=kind.equals("movie")?"vod":kind;
            JSONArray a=new JSONArray(read(api("get_"+k+"_categories","")));
            for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&!o.optString("category_id").isEmpty())result.add(new Group(o.optString("category_id"),o.optString("category_name","Other")));}
        }
        groups.put(kind,result);return result;
    }
    synchronized List<Item> items(String kind,String group) throws Exception {
        String key=kind+":"+group;
        if(cache.containsKey(key))return cache.get(key);
        ArrayList<Item> result=new ArrayList<>();
        if(isM3u()){
            if(kind.equals("live")){loadPlaylist();for(Item i:playlist)if(group.isEmpty()||i.group.equals(group))result.add(i);}
        }else{
            String action=kind.equals("live")?"get_live_streams":kind.equals("movie")?"get_vod_streams":"get_series";
            JSONArray a=new JSONArray(read(api(action,group.isEmpty()?"":"&category_id="+enc(group))));
            for(int i=0;i<a.length();i++){
                JSONObject o=a.optJSONObject(i);if(o==null)continue;
                String id=o.optString(kind.equals("series")?"series_id":"stream_id","");
                if(id.isEmpty()||id.equals("null"))continue;
                String ext=o.optString("container_extension",kind.equals("live")?"ts":"mp4"); if(ext.isEmpty()||ext.equals("null"))ext=kind.equals("live")?"ts":"mp4";
                result.add(new Item(id,o.optString("name","Untitled"),o.optString("category_id"),kind,"",ext));
            }
        }
        cache.put(key,result);return result;
    }
    synchronized List<Item> episodes(Item series) throws Exception{
        String key="episodes:"+series.id;if(cache.containsKey(key))return cache.get(key);
        JSONObject j=new JSONObject(read(api("get_series_info","&series_id="+enc(series.id))));
        Object raw=j.opt("episodes");ArrayList<Item> result=new ArrayList<>();
        if(raw instanceof JSONObject){
            JSONObject seasons=(JSONObject)raw;ArrayList<String> keys=new ArrayList<>();Iterator<String> it=seasons.keys();while(it.hasNext())keys.add(it.next());
            Collections.sort(keys,(a,b)->{try{return Integer.compare(Integer.parseInt(a),Integer.parseInt(b));}catch(Exception e){return a.compareTo(b);}});
            for(String season:keys)appendEpisodes(result,seasons.optJSONArray(season),season);
        }else if(raw instanceof JSONArray){JSONArray seasons=(JSONArray)raw;for(int i=0;i<seasons.length();i++)appendEpisodes(result,seasons.optJSONArray(i),Integer.toString(i+1));}
        cache.put(key,result);return result;
    }
    private void appendEpisodes(List<Item> result,JSONArray a,String season){
        if(a==null)return;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;String id=o.optString("id");if(id.isEmpty())continue;
            result.add(new Item(id,"S"+season+" E"+o.optString("episode_num",Integer.toString(i+1))+"  "+o.optString("title"),season,"episode","",o.optString("container_extension","mp4")));
        }
    }
    String stream(Item i){
        if(!i.url.isEmpty())return i.url;
        String type=i.type.equals("episode")?"series":i.type;
        return server+"/"+type+"/"+enc(user)+"/"+enc(pass)+"/"+enc(i.id)+"."+enc(i.extension);
    }
    synchronized String guide(Item i) throws Exception {
        if(isM3u()||!i.type.equals("live"))return "Programme guide is not available for this item.";
        JSONArray a=new JSONObject(read(api("get_short_epg","&stream_id="+enc(i.id)+"&limit=4"))).optJSONArray("epg_listings");
        if(a==null||a.length()==0)return "No programme data from provider.";
        StringBuilder b=new StringBuilder();
        for(int n=0;n<a.length();n++){JSONObject o=a.optJSONObject(n);if(o==null)continue;b.append(o.optString("start")).append("  ").append(decode(o.optString("title"))).append("\n").append(decode(o.optString("description"))).append("\n\n");}
        return b.toString();
    }
    private String decode(String s){try{return new String(android.util.Base64.decode(s,android.util.Base64.DEFAULT),StandardCharsets.UTF_8);}catch(Exception e){return s;}}
}

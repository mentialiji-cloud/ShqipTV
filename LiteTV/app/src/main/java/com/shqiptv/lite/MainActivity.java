package com.shqiptv.lite;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.text.*;
import android.text.method.PasswordTransformationMethod;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int BG=Color.rgb(10,18,26), PANEL=Color.rgb(22,34,46), RED=Color.rgb(193,41,62), WHITE=0xfff5f6fa, MUTED=0xffa8b5c3;
    private final ExecutorService worker=Executors.newFixedThreadPool(2);
    private final Handler main=new Handler(Looper.getMainLooper());
    private android.content.SharedPreferences prefs;
    private Catalog catalog;
    private LinearLayout root,body;
    private String screen="home", kind="live",group="",listTitle="",listParent="categories";
    private List<Catalog.Item> original=Collections.emptyList(),visible=Collections.emptyList();
    private List<Catalog.Group> currentGroups=Collections.emptyList();
    private Catalog.Item currentSeries,playing;
    private int generation=0,selected=0;
    private ExoPlayer player;
    private PlayerView playerView;
    private TextView playbackMessage;
    private String searchText="";
    private int filterSequence=0;
    private boolean opening=false;

    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs=getSharedPreferences("lite",MODE_PRIVATE);
        if(prefs.contains("server")){
            catalog=new Catalog(prefs.getString("server",""),prefs.getString("user",""),prefs.getString("pass",""),prefs.getString("m3u",""));
            home();
        }else login(false);
    }
    int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private TextView text(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private StateListDrawable focusBg(){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},bg(RED,8));
        d.addState(new int[]{android.R.attr.state_pressed},bg(RED,8));
        d.addState(new int[]{},bg(PANEL,8));return d;
    }
    private Button button(String label,Runnable run){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(16);b.setTextColor(WHITE);b.setBackground(focusBg());b.setFocusable(true);b.setPadding(dp(15),0,dp(15),0);
        b.setOnClickListener(v->run.run());return b;
    }
    private void shell(String name,String title,String subtitle){
        generation++;screen=name;releasePlayer();
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setPadding(dp(26),dp(17),dp(26),dp(18));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=text("SHQIP  TV  LITE",15,0xffff727d);brand.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(brand,new LinearLayout.LayoutParams(0,dp(42),1));
        if(!name.equals("home")&&!name.equals("login"))header.addView(button("Home",this::home),new LinearLayout.LayoutParams(dp(100),dp(42)));
        root.addView(header);
        TextView h=text(title,27,WHITE);h.setTypeface(Typeface.DEFAULT_BOLD);root.addView(h,new LinearLayout.LayoutParams(-1,dp(46)));
        if(!subtitle.isEmpty())root.addView(text(subtitle,14,MUTED),new LinearLayout.LayoutParams(-1,dp(32)));
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
    }
    private void addButton(LinearLayout into,String s,Runnable r){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.topMargin=dp(8);into.addView(button(s,r),p);
    }
    private void home(){
        if(catalog==null){login(false);return;}
        shell("home","Watch your way","Choose what you want to watch. Your playlist loads only when you open a section.");
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        Button live=tile("Live TV",()->openCategories("live"));row.addView(live,new LinearLayout.LayoutParams(0,dp(115),1));
        if(!catalog.isM3u()){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(115),1);p.leftMargin=dp(12);row.addView(tile("Movies",()->openCategories("movie")),p);
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,dp(115),1);q.leftMargin=dp(12);row.addView(tile("Series",()->openCategories("series")),q);
        }
        body.addView(row,new LinearLayout.LayoutParams(-1,dp(125)));
        addButton(body,"Favorites",()->savedList("Favorites","favorites"));
        addButton(body,"Recently watched",()->savedList("Recently watched","recent"));
        addButton(body,"Playlist settings",this::settings);
        live.requestFocus();
    }
    private Button tile(String label,Runnable r){Button b=button(label,r);b.setTextSize(23);return b;}
    private void settings(){
        shell("settings","Playlist settings",catalog.isM3u()?"M3U playlist":"Xtream Codes account");
        addButton(body,"Change playlist",()->login(true));
        addButton(body,"Refresh catalog",()->{catalog=new Catalog(catalog.server,catalog.user,catalog.pass,catalog.m3u);home();});
        addButton(body,"Buffer: "+(prefs.getBoolean("stable",false)?"Stable":"Fast")+"  •  press to change",()->{prefs.edit().putBoolean("stable",!prefs.getBoolean("stable",false)).apply();settings();});
        addButton(body,"Back",this::home);
        body.getChildAt(0).requestFocus();
    }
    private EditText field(String hint,String value,boolean password){
        EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setTextSize(16);e.setHint(hint);e.setText(value);
        e.setBackground(focusBg());e.setPadding(dp(14),0,dp(10),0);if(password)e.setTransformationMethod(PasswordTransformationMethod.getInstance());return e;
    }
    private void login(boolean existing){
        shell("login","Connect your IPTV playlist","Enter your own provider details. No channels are included.");
        ScrollView scroll=new ScrollView(this);LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);scroll.addView(form);body.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        EditText server=field("Server URL  (https://…)",existing&&catalog!=null?catalog.server:"",false);
        EditText user=field("Username",existing&&catalog!=null?catalog.user:"",false);
        EditText pass=field("Password",existing&&catalog!=null?catalog.pass:"",true);
        EditText m3u=field("Or M3U playlist URL",existing&&catalog!=null?catalog.m3u:"",false);
        for(EditText e:new EditText[]{server,user,pass,m3u}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.bottomMargin=dp(8);form.addView(e,p);}
        TextView status=text("",15,MUTED);form.addView(status);
        Button save=button("Connect",()->{
            if(opening)return;String s=server.getText().toString().trim(),u=user.getText().toString().trim(),p=pass.getText().toString(),m=m3u.getText().toString().trim();
            if(m.isEmpty()&&(s.isEmpty()||u.isEmpty()||p.isEmpty())){status.setText("Enter server, username and password, or an M3U URL.");return;}
            String address=m.isEmpty()?s:m;
            if(!address.startsWith("http://")&&!address.startsWith("https://")){status.setText("The URL must start with http:// or https://");return;}
            ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
            Catalog c=new Catalog(s,u,p,m);opening=true;status.setText("Connecting to provider…");int token=generation;
            worker.execute(()->{try{c.validate();main.post(()->{opening=false;if(token!=generation)return;
                if(catalog!=null&&(!catalog.server.equals(c.server)||!catalog.user.equals(c.user)||!catalog.m3u.equals(c.m3u)||!catalog.pass.equals(c.pass)))prefs.edit().remove("favorites").remove("recent").apply();
                prefs.edit().putString("server",s).putString("user",u).putString("pass",p).putString("m3u",m).apply();catalog=c;home();
            });}catch(Exception ex){main.post(()->{opening=false;if(token==generation)status.setText("Could not connect. Check your URL, account and internet.");});}});
        });form.addView(save,new LinearLayout.LayoutParams(-1,dp(50)));
        if(existing)addButton(form,"Cancel",this::home);
        save.requestFocus();
    }
    private String kindTitle(String k){return k.equals("live")?"Live TV":k.equals("movie")?"Movies":"Series";}
    private interface Task<T>{T run()throws Exception;}
    private interface Done<T>{void run(T value);}
    private <T> void load(Task<T> task,Done<T> done,Runnable retry){
        int token=generation;TextView loading=text("Loading from your provider…",18,MUTED);body.addView(loading);
        worker.execute(()->{try{T value=task.run();main.post(()->{if(token==generation){body.removeAllViews();done.run(value);}});}
        catch(Exception e){main.post(()->{if(token==generation){body.removeAllViews();body.addView(text("Could not load this section. Check your connection or provider.",17,WHITE));addButton(body,"Retry",retry);addButton(body,"Home",this::home);body.getChildAt(1).requestFocus();}});}});
    }
    private void openCategories(String k){
        kind=k; shell("categories",kindTitle(k),"Select a category");
        Catalog c=catalog;load(()->c.groups(k),g->{currentGroups=g;renderGroups(g);},()->openCategories(k));
    }
    private void renderGroups(List<Catalog.Group> g){
        ArrayList<Catalog.Group> list=new ArrayList<>(g);
        list.add(new Catalog.Group("","All "+kindTitle(kind).toLowerCase(Locale.ROOT)));
        ListView view=listView(list);body.addView(view,new LinearLayout.LayoutParams(-1,-1));
        view.setOnItemClickListener((p,v,pos,id)->openItems(kind,list.get(pos).id,list.get(pos).name));view.requestFocus();
    }
    private void openItems(String k,String category,String title){
        kind=k;group=category;listTitle=title;listParent="categories";searchText="";selected=0;
        shell("items",title,"Select a title to play. Hold OK for guide and favorites.");
        Catalog c=catalog;load(()->c.items(k,category),items->{original=items;renderItems();},()->openItems(k,category,title));
    }
    private void openSeries(Catalog.Item series){
        currentSeries=series;listTitle=series.name;listParent="series";searchText="";selected=0;
        shell("items",series.name,"Choose an episode");
        Catalog c=catalog;load(()->c.episodes(series),items->{original=items;renderItems();},()->openSeries(series));
    }
    private void savedList(String title,String key){
        listTitle=title;listParent="home";searchText="";selected=0;original=readItems(key);
        shell("items",title,"Select a title to play");renderItems();
    }
    private <T> ListView listView(List<T> data){
        ListView view=new ListView(this);view.setBackgroundColor(BG);view.setDivider(new android.graphics.drawable.ColorDrawable(BG));view.setDividerHeight(dp(3));view.setSelector(new android.graphics.drawable.ColorDrawable(RED));
        view.setDrawSelectorOnTop(false);view.setFocusable(true);view.setItemsCanFocus(false);
        view.setAdapter(new ArrayAdapter<T>(this,android.R.layout.simple_list_item_1,data){
            @Override public View getView(int position,View convert,android.view.ViewGroup parent){
                TextView t=convert instanceof TextView?(TextView)convert:text("",18,WHITE);T item=getItem(position);t.setText(item==null?"":item.toString());
                t.setTextSize(18);t.setTextColor(WHITE);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);t.setPadding(dp(15),0,dp(10),0);
                t.setLayoutParams(new AbsListView.LayoutParams(-1,dp(48)));return t;
            }
        });return view;
    }
    private void renderItems(){
        body.removeAllViews();EditText find=field("Filter this list",searchText,false);body.addView(find,new LinearLayout.LayoutParams(-1,dp(43)));
        TextView count=text("",13,MUTED);body.addView(count,new LinearLayout.LayoutParams(-1,dp(28)));
        LinearLayout listArea=new LinearLayout(this);listArea.setOrientation(LinearLayout.VERTICAL);body.addView(listArea,new LinearLayout.LayoutParams(-1,0,1));
        Done<List<Catalog.Item>> populate=items->{
            visible=items;
            count.setText(visible.size()+" items");
            listArea.removeAllViews();
            if(visible.isEmpty()){listArea.addView(text("Nothing to display",18,MUTED));return;}
            ListView v=listView(visible);listArea.addView(v,new LinearLayout.LayoutParams(-1,-1));
            v.setSelection(Math.min(selected,visible.size()-1));
            v.setOnItemClickListener((p,item,pos,id)->{selected=pos;Catalog.Item i=visible.get(pos);if(i.type.equals("series"))openSeries(i);else play(i);});
            v.setOnItemLongClickListener((p,item,pos,id)->{itemMenu(visible.get(pos));return true;});
        };
        Runnable filter=()->{
            final int ticket=++filterSequence, page=generation;
            final String q=searchText.toLowerCase(Locale.ROOT);
            final List<Catalog.Item> source=original;
            if(q.isEmpty()){populate.run(source);return;}
            main.postDelayed(()->{
                if(ticket!=filterSequence||page!=generation)return;
                worker.execute(()->{ArrayList<Catalog.Item> matches=new ArrayList<>();
                    for(Catalog.Item i:source)if(i.name.toLowerCase(Locale.ROOT).contains(q))matches.add(i);
                    main.post(()->{if(ticket==filterSequence&&page==generation)populate.run(matches);});
                });
            },180);
        };
        filter.run();
        find.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){searchText=s.toString();selected=0;filter.run();}public void afterTextChanged(Editable e){}});
        if(listArea.getChildCount()>0)listArea.getChildAt(0).requestFocus();
    }
    private List<Catalog.Item> readItems(String key){
        ArrayList<Catalog.Item> items=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString(key,"[]"));for(int i=0;i<a.length();i++)items.add(Catalog.Item.from(a.getJSONObject(i)));}catch(Exception ignored){}return items;
    }
    private boolean same(Catalog.Item a,Catalog.Item b){return a.type.equals(b.type)&&a.id.equals(b.id);}
    private void saveItems(String key,List<Catalog.Item> items){
        JSONArray a=new JSONArray();for(Catalog.Item i:items)try{a.put(i.json());}catch(Exception ignored){}prefs.edit().putString(key,a.toString()).apply();
    }
    private void recent(Catalog.Item i){List<Catalog.Item> list=readItems("recent");list.removeIf(x->same(x,i));list.add(0,i);if(list.size()>30)list=list.subList(0,30);saveItems("recent",list);}
    private void itemMenu(Catalog.Item item){
        List<Catalog.Item> favorites=readItems("favorites");boolean isFavorite=false;for(Catalog.Item i:favorites)if(same(i,item))isFavorite=true;
        String[] choices={isFavorite?"Remove favorite":"Add favorite","Programme guide"};
        new AlertDialog.Builder(this).setTitle(item.name).setItems(choices,(dialog,which)->{
            if(which==0){if(!favorites.removeIf(i->same(i,item)))favorites.add(item);saveItems("favorites",favorites);Toast.makeText(this,"Favorites updated",Toast.LENGTH_SHORT).show();}
            else {Catalog c=catalog;worker.execute(()->{String guide;try{guide=c.guide(item);}catch(Exception e){guide="Programme guide unavailable.";}final String result=guide;main.post(()->{if(!isFinishing())new AlertDialog.Builder(this).setTitle(item.name).setMessage(result).setPositiveButton("Close",null).show();});});}
        }).show();
    }
    private void play(Catalog.Item item){
        generation++;screen="player";playing=item;recent(item);releasePlayer();
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
        playerView=new PlayerView(this);playerView.setUseController(true);playerView.setControllerShowTimeoutMs(2500);frame.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
        playbackMessage=text("Connecting…",16,WHITE);playbackMessage.setPadding(dp(18),dp(8),dp(18),dp(8));playbackMessage.setBackgroundColor(0xb0000000);
        FrameLayout.LayoutParams msg=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);msg.setMargins(dp(20),dp(20),0,0);frame.addView(playbackMessage,msg);
        setContentView(frame);startPlayer();playerView.requestFocus();
    }
    private void startPlayer(){
        if(playing==null||playerView==null||player!=null)return;
        boolean stable=prefs.getBoolean("stable",false);
        DefaultLoadControl load=new DefaultLoadControl.Builder().setBufferDurationsMs(stable?15000:3000,stable?40000:12000,stable?1500:450,stable?2500:1000).build();
        player=new ExoPlayer.Builder(this).setLoadControl(load).build();playerView.setPlayer(player);
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){if(playbackMessage==null)return;
                if(state==Player.STATE_READY)playbackMessage.setVisibility(View.GONE);
                else if(state==Player.STATE_BUFFERING){playbackMessage.setText("Buffering • "+playing.name);playbackMessage.setVisibility(View.VISIBLE);}
                else if(state==Player.STATE_ENDED){playbackMessage.setText("Playback ended");playbackMessage.setVisibility(View.VISIBLE);}
            }
            @Override public void onPlayerError(PlaybackException e){if(playbackMessage!=null){playbackMessage.setText("Cannot play stream. Press Back or MENU for retry.");playbackMessage.setVisibility(View.VISIBLE);}}
        });
        tune(playing);
    }
    private void tune(Catalog.Item i){
        playing=i;recent(i);if(player==null)return;
        playbackMessage.setText("Connecting • "+i.name);playbackMessage.setVisibility(View.VISIBLE);
        player.setMediaItem(MediaItem.fromUri(catalog.stream(i)));player.prepare();player.play();
    }
    private void releasePlayer(){if(playerView!=null)playerView.setPlayer(null);if(player!=null){player.release();player=null;}}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(screen.equals("player")&&e.getAction()==KeyEvent.ACTION_DOWN){
            int key=e.getKeyCode();
            if(key==KeyEvent.KEYCODE_CHANNEL_UP||key==KeyEvent.KEYCODE_CHANNEL_DOWN){
                if(playing!=null&&playing.type.equals("live")&&!visible.isEmpty()){int n=selected+(key==KeyEvent.KEYCODE_CHANNEL_UP?1:-1);if(n>=0&&n<visible.size()&&visible.get(n).type.equals("live")){selected=n;tune(visible.get(n));}return true;}
            }
            if(key==KeyEvent.KEYCODE_MENU){new AlertDialog.Builder(this).setTitle(playing.name).setItems(new String[]{"Retry stream","Favorites / guide","Back to list"},(d,w)->{if(w==0)tune(playing);else if(w==1)itemMenu(playing);else onBackPressed();}).show();return true;}
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){
        if(screen.equals("player")){shell("items",listTitle,"Select a title to play");renderItems();}
        else if(screen.equals("items")){
            if(listParent.equals("series"))openItems("series",group,kindTitle("series"));
            else if(listParent.equals("categories")){shell("categories",kindTitle(kind),"Select a category");renderGroups(currentGroups);}
            else home();
        }else if(screen.equals("home")||screen.equals("login")&&catalog==null)super.onBackPressed();else home();
    }
    @Override protected void onStop(){super.onStop();releasePlayer();}
    @Override protected void onStart(){super.onStart();if(screen.equals("player")&&playing!=null)startPlayer();}
    @Override protected void onDestroy(){generation++;releasePlayer();worker.shutdownNow();super.onDestroy();}
}

#include <jni.h>
#include <algorithm>
#include <cmath>
#include <sstream>
#include <string>
#include <vector>
#include <utility>

/*
 * ClassicMania native menu.
 * Visual design, navigation, hit testing, animation, option editing and key
 * remapping are implemented in C++. Android Canvas is only the drawing target.
 */
namespace ManiaMenu {
static constexpr int NONE=0, START_GAME=1, OPEN_GITHUB=2;
static constexpr int TITLE=0, OPTIONS=1, CREDITS=2;
static constexpr int NAVY=0xFF0B1A52, BLUE1=0xFF1B3FB0, BLUE2=0xFF2A5AE8;
static constexpr int YELLOW=0xFFFFD21F, RED=0xFFE8352B, GREEN=0xFF2EC27E;
static constexpr int WHITE=0xFFFFFFFF, DARK=0xCC000000;

// Menu palettes follow the saved button theme, so choosing CRASH PS1, LUIGI
// or MARIO restyles the whole pre-game menu, not only the touch buttons.
// Values 0-4 keep their old meaning; MARIO is appended as 5 so themes saved
// by older APKs still load as the same theme.
struct Palette { int dark,bg1,bg2,accent,accent2,selected,panel; };
static int gTheme=0;
static Palette pal(){
    switch(gTheme){
        case 3: return {(int)0xFF123524,(int)0xFF1E5B3A,(int)0xFF2E7D4F,(int)0xFFFF8B32,(int)0xFF8B5A2B,(int)0xFFFFC53D,(int)0xFF3B2416}; // Crash PS1 jungle/crate
        case 4: return {(int)0xFF0B2E1F,(int)0xFF14532D,(int)0xFF1E7A46,(int)0xFF43B85B,(int)0xFF2B5EA7,(int)0xFFFFFFFF,(int)0xFF0F3D27}; // Luigi green/blue
        case 5: return {(int)0xFF1B4F9C,(int)0xFF3FA7E0,(int)0xFF6EC6F0,(int)0xFFE52521,(int)0xFF2EAD33,(int)0xFFFFD21F,(int)0xFFB03A1F}; // Mario sky/red/green
        default:return {NAVY,BLUE1,BLUE2,YELLOW,RED,YELLOW,NAVY};
    }
}

struct Settings {
    bool fps=true, crt=true, smooth=true, joystick=false, menuMusic=true;
    int cap=0, scale=100, pixel=48, music=70, sfx=80;
    int language=0, buttonTheme=0, controlSize=100, padX=0, padY=0, buttonsX=0, buttonsY=0, fpsColor=0, textSize=100;
    int keys[7]={0x26,0x28,0x25,0x27,0x5A,0x58,0x0D};
};
struct State {
    int screen=TITLE, mainIndex=0, optionIndex=0, tab=0, scroll=0, waitingKey=-1;
    float width=0, height=0, touchStartY=0;
    int touchStartScroll=0;
    bool touchMoved=false;
    jobject avatar=nullptr;
    Settings cfg;
};
struct Row { const char *name; int type; int index; };
enum { FPS, CAP, FPS_COLOR, RENDER_SCALE, CRT, PIXEL, SMOOTH, KEY, RESET_KEYS, BUTTON_THEME, JOYSTICK, CONTROL_SIZE, PAD_X, PAD_Y, BUTTONS_X, BUTTONS_Y, RESET_TOUCH, MENU_MUSIC, MUSIC, SFX, LANGUAGE, TEXT_SIZE };

static int clampi(int v,int a,int b){return std::max(a,std::min(b,v));}
static float scaleFor(float w,float h){return std::max(.7f,std::min(1.35f,std::min(w/860.f,h/480.f)));}
static std::string tr(const State &s,const std::string &pt){
    if(s.cfg.language==1){
        static const std::pair<const char*,const char*> m[]={
            {"EDICAO CLASSICA","CLASSIC EDITION"},{"JOGAR","PLAY"},{"OPCOES","OPTIONS"},{"CREDITOS","CREDITS"},
            {"Contador de FPS","FPS counter"},{"Frequencia da tela","Refresh rate"},{"Cor do FPS","FPS color"},
            {"Escala grafica","Graphics scale"},{"Filtro CRT","CRT filter"},{"Tamanho do pixel","Pixel size"},{"Suavizacao","Smoothing"},
            {"Tema do menu e botoes","Menu and button theme"},{"D-pad ou joystick","D-pad / joystick"},{"D-PAD","D-PAD"},{"JOYSTICK","JOYSTICK"},{"D-PAD","D-PAD"},{"JOYSTICK","JOYSTICK"},{"D-PAD","D-PAD"},{"JOYSTICK","JOYSTICK"},{"Tamanho dos botoes","Button size"},
            {"Posicao D-pad X","D-pad position X"},{"Posicao D-pad Y","D-pad position Y"},{"Posicao botoes X","Buttons position X"},
            {"Posicao botoes Y","Buttons position Y"},{"Restaurar posicoes","Reset touch layout"},{"Silenciar musica do menu","Mute menu music"},
            {"Musica","Music"},{"Efeitos","Sound effects"},{"Idioma","Language"},{"Tamanho do texto","Text size"},
            {"Cima","Up"},{"Baixo","Down"},{"Esquerda","Left"},{"Direita","Right"},{"Pular","Jump"},{"Girar","Spin"},{"Pausar","Pause"},
            {"Restaurar controles","Reset keyboard"},{"GRAFICOS","VIDEO"},{"CONTROLES","CONTROLS"},{"AUDIO","AUDIO"},{"INTERFACE","INTERFACE"},
            {"LIGADO","ON"},{"DESLIGADO","OFF"},{"SILENCIADA","MUTED"},{"PIXEL PURO","PURE PIXEL"},
            {"AMARELO","YELLOW"},{"AZUL","BLUE"},{"VERDE","GREEN"},{"VERMELHO","RED"},{"BRANCO","WHITE"},
            {"PORTUGUES","PORTUGUESE"},{"ESPANOL","SPANISH"},
            {"Sonic e Sonic Mania pertencem a SEGA.","Sonic and Sonic Mania are property of SEGA."},
            {"Menu e interface originais para este port Android.","Original menu and interface for this Android port."},
            {"VOLTAR","BACK"},
            {"SETAS: NAVEGAR    ESQUERDA / DIREITA: ALTERAR    ENTER: CONFIRMAR","ARROWS: MOVE    LEFT / RIGHT: CHANGE    ENTER: SELECT"},
            {"SETA CIMA / BAIXO: ESCOLHER    ENTER: CONFIRMAR    ESC: VOLTAR","UP / DOWN: SELECT    ENTER: CONFIRM    ESC: BACK"},
            {"APERTE A TECLA DESEJADA - ESC CANCELA","PRESS A KEY - ESC CANCELS"},
            {"FEITO COM CHATGPT","MADE WITH CHATGPT"}
        };
        for(const auto &p:m)if(pt==p.first)return p.second;
    } else if(s.cfg.language==2){
        static const std::pair<const char*,const char*> m[]={
            {"EDICAO CLASSICA","EDICION CLASICA"},{"JOGAR","JUGAR"},{"OPCOES","OPCIONES"},{"CREDITOS","CREDITOS"},
            {"Contador de FPS","Contador FPS"},{"Frequencia da tela","Frecuencia de pantalla"},{"Cor do FPS","Color del FPS"},
            {"Escala grafica","Escala grafica"},{"Filtro CRT","Filtro CRT"},{"Tamanho do pixel","Tamano del pixel"},{"Suavizacao","Suavizado"},
            {"Tema do menu e botoes","Tema del menu y botones"},{"D-pad ou joystick","D-pad / joystick"},{"Tamanho dos botoes","Tamano de botones"},
            {"Posicao D-pad X","Posicion D-pad X"},{"Posicao D-pad Y","Posicion D-pad Y"},{"Posicao botoes X","Posicion botones X"},
            {"Posicao botoes Y","Posicion botones Y"},{"Restaurar posicoes","Restaurar posiciones"},{"Silenciar musica do menu","Silenciar musica del menu"},
            {"Musica","Musica"},{"Efeitos","Efectos de sonido"},{"Idioma","Idioma"},{"Tamanho do texto","Tamano del texto"},
            {"Cima","Arriba"},{"Baixo","Abajo"},{"Esquerda","Izquierda"},{"Direita","Derecha"},{"Pular","Saltar"},{"Girar","Girar"},{"Pausar","Pausar"},
            {"Restaurar controles","Restaurar teclado"},{"GRAFICOS","GRAFICOS"},{"CONTROLES","CONTROLES"},{"AUDIO","AUDIO"},{"INTERFACE","INTERFAZ"},
            {"LIGADO","ACTIVADO"},{"DESLIGADO","DESACTIVADO"},{"SILENCIADA","SILENCIADA"},{"PIXEL PURO","PIXEL PURO"},
            {"AMARELO","AMARILLO"},{"AZUL","AZUL"},{"VERDE","VERDE"},{"VERMELHO","ROJO"},{"BRANCO","BLANCO"},
            {"PORTUGUES","PORTUGUES"},{"ESPANOL","ESPANOL"},
            {"Sonic e Sonic Mania pertencem a SEGA.","Sonic y Sonic Mania pertenecen a SEGA."},
            {"Menu e interface originais para este port Android.","Menu e interfaz originales para este port de Android."},
            {"VOLTAR","VOLVER"},
            {"SETAS: NAVEGAR    ESQUERDA / DIREITA: ALTERAR    ENTER: CONFIRMAR","FLECHAS: MOVER    IZQ. / DER.: CAMBIAR    ENTER: ELEGIR"},
            {"SETA CIMA / BAIXO: ESCOLHER    ENTER: CONFIRMAR    ESC: VOLTAR","ARRIBA / ABAJO: ELEGIR    ENTER: CONFIRMAR    ESC: VOLVER"},
            {"APERTE A TECLA DESEJADA - ESC CANCELA","PULSA UNA TECLA - ESC CANCELA"},{"FEITO COM CHATGPT","HECHO CON CHATGPT"}
        };
        for(const auto &p:m)if(pt==p.first)return p.second;
    }
    return pt;
}
static std::vector<Row> rows(const State &s){
    if(s.tab==0)return {{"Contador de FPS",FPS,0},{"Taxa da tela",CAP,0},{"Cor do FPS",FPS_COLOR,0},{"Escala grafica",RENDER_SCALE,0},{"Filtro CRT",CRT,0},{"Tamanho do pixel",PIXEL,0},{"Suavizacao",SMOOTH,0}};
    if(s.tab==1)return {{"Tema do menu e botoes",BUTTON_THEME,0},{"D-pad ou joystick",JOYSTICK,0},{"Tamanho dos botoes",CONTROL_SIZE,0},{"Posicao D-pad X",PAD_X,0},{"Posicao D-pad Y",PAD_Y,0},{"Posicao botoes X",BUTTONS_X,0},{"Posicao botoes Y",BUTTONS_Y,0},{"Restaurar posicoes",RESET_TOUCH,0},{"Cima",KEY,0},{"Baixo",KEY,1},{"Esquerda",KEY,2},{"Direita",KEY,3},{"Pular",KEY,4},{"Girar",KEY,5},{"Pausar",KEY,6},{"Restaurar controles",RESET_KEYS,0}};
    if(s.tab==2)return {{"Silenciar musica do menu",MENU_MUSIC,0},{"Musica",MUSIC,0},{"Efeitos",SFX,0}};
    return {{"Idioma",LANGUAGE,0},{"Tamanho do texto",TEXT_SIZE,0}};
}
static const char *keyName(int k){
    switch(k){case 0x26:return "Seta Cima";case 0x28:return "Seta Baixo";
    case 0x25:return "Seta Esquerda";case 0x27:return "Seta Direita";
    case 0x0D:return "Enter";case 0x1B:return "Esc";case 0x20:return "Espaco";
    case 0x09:return "Tab";case 0x08:return "Backspace";default:break;}
    static thread_local char out[8];
    if((k>='A'&&k<='Z')||(k>='0'&&k<='9')){out[0]=(char)k;out[1]=0;return out;}
    return "Tecla";
}

class Draw {
public:
    JNIEnv *e; jobject c,p; jclass pc,cc,rf; jobject fill,stroke,face;
    jmethodID color,style,strokeWidth,textSize,anti,typeface,textSkew,shadow,clearShadow,alpha;
    jmethodID rect,round,text,circle,save,restore,rotate,skew,bitmap,rectCtor,typefaceCreate;
    Draw(JNIEnv *env,jobject canvas):e(env),c(canvas){
        pc=e->FindClass("android/graphics/Paint"); cc=e->FindClass("android/graphics/Canvas");
        rf=e->FindClass("android/graphics/RectF");
        jmethodID ctor=e->GetMethodID(pc,"<init>","(I)V"); p=e->NewObject(pc,ctor,3);
        color=e->GetMethodID(pc,"setColor","(I)V");
        style=e->GetMethodID(pc,"setStyle","(Landroid/graphics/Paint$Style;)V");
        strokeWidth=e->GetMethodID(pc,"setStrokeWidth","(F)V");
        textSize=e->GetMethodID(pc,"setTextSize","(F)V");
        anti=e->GetMethodID(pc,"setAntiAlias","(Z)V");
        typeface=e->GetMethodID(pc,"setTypeface","(Landroid/graphics/Typeface;)Landroid/graphics/Typeface;");
        textSkew=e->GetMethodID(pc,"setTextSkewX","(F)V");
        shadow=e->GetMethodID(pc,"setShadowLayer","(FFFI)V");
        clearShadow=e->GetMethodID(pc,"clearShadowLayer","()V");
        alpha=e->GetMethodID(pc,"setAlpha","(I)V");
        rect=e->GetMethodID(cc,"drawRect","(FFFFLandroid/graphics/Paint;)V");
        round=e->GetMethodID(cc,"drawRoundRect","(FFFFFFLandroid/graphics/Paint;)V");
        text=e->GetMethodID(cc,"drawText","(Ljava/lang/String;FFLandroid/graphics/Paint;)V");
        circle=e->GetMethodID(cc,"drawCircle","(FFFLandroid/graphics/Paint;)V");
        save=e->GetMethodID(cc,"save","()I"); restore=e->GetMethodID(cc,"restore","()V");
        rotate=e->GetMethodID(cc,"rotate","(FFF)V"); skew=e->GetMethodID(cc,"skew","(FF)V");
        bitmap=e->GetMethodID(cc,"drawBitmap","(Landroid/graphics/Bitmap;Landroid/graphics/Rect;Landroid/graphics/RectF;Landroid/graphics/Paint;)V");
        rectCtor=e->GetMethodID(rf,"<init>","(FFFF)V");
        jclass tf=e->FindClass("android/graphics/Typeface");
        jmethodID create=e->GetStaticMethodID(tf,"create","(Ljava/lang/String;I)Landroid/graphics/Typeface;");
        jstring family=e->NewStringUTF("sans-serif-black"); face=e->CallStaticObjectMethod(tf,create,family,3);
        e->DeleteLocalRef(family); e->DeleteLocalRef(tf);
        jclass sc=e->FindClass("android/graphics/Paint$Style");
        jfieldID ff=e->GetStaticFieldID(sc,"FILL","Landroid/graphics/Paint$Style;");
        jfieldID sf=e->GetStaticFieldID(sc,"STROKE","Landroid/graphics/Paint$Style;");
        fill=e->GetStaticObjectField(sc,ff); stroke=e->GetStaticObjectField(sc,sf); e->DeleteLocalRef(sc);
        e->CallVoidMethod(p,anti,JNI_TRUE); e->CallVoidMethod(p,typeface,face);
        e->CallVoidMethod(p,textSkew,-0.08f);
    }
    ~Draw(){e->DeleteLocalRef(face);e->DeleteLocalRef(fill);e->DeleteLocalRef(stroke);
        e->DeleteLocalRef(p);e->DeleteLocalRef(rf);e->DeleteLocalRef(cc);e->DeleteLocalRef(pc);}
    void set(int col){e->CallVoidMethod(p,style,fill);e->CallVoidMethod(p,color,col);}
    void rectf(float l,float t,float r,float b,int col){set(col);e->CallVoidMethod(c,rect,l,t,r,b,p);}
    void rr(float l,float t,float r,float b,float rad,int col){set(col);e->CallVoidMethod(c,round,l,t,r,b,rad,rad,p);}
    void outline(float l,float t,float r,float b,float rad,float sw,int col){
        e->CallVoidMethod(p,style,stroke);e->CallVoidMethod(p,strokeWidth,sw);
        e->CallVoidMethod(p,color,col);e->CallVoidMethod(c,round,l,t,r,b,rad,rad,p);
        e->CallVoidMethod(p,style,fill);
    }
    void circ(float x,float y,float r,int col){set(col);e->CallVoidMethod(c,circle,x,y,r,p);}
    void txt(const std::string &v,float x,float y,float size,int col,bool sh=false){
        set(col);e->CallVoidMethod(p,textSize,size);
        if(sh)e->CallVoidMethod(p,shadow,4.f,2.f,3.f,pal().accent2);
        jstring str=e->NewStringUTF(v.c_str());e->CallVoidMethod(c,text,str,x,y,p);e->DeleteLocalRef(str);
        if(sh)e->CallVoidMethod(p,clearShadow);
    }
    void saveC(){e->CallIntMethod(c,save);} void restoreC(){e->CallVoidMethod(c,restore);}
    void rotateC(float a,float x,float y){e->CallVoidMethod(c,rotate,a,x,y);}
    void skewC(float x,float y){e->CallVoidMethod(c,skew,x,y);}
    void drawAvatar(jobject bmp,float l,float t,float r,float b){
        if(!bmp)return; jobject dst=e->NewObject(rf,rectCtor,l,t,r,b);
        e->CallVoidMethod(c,bitmap,bmp,nullptr,dst,p);e->DeleteLocalRef(dst);
    }
};

static void themeDecor(Draw &d,float w,float h){
    // Original geometric decorations in the spirit of each theme; no game art.
    if(gTheme==5){ // Mario: sky, clouds, hills, pipe and brick ground
        d.circ(w*.16f,h*.16f,h*.055f,WHITE);d.circ(w*.21f,h*.14f,h*.07f,WHITE);d.circ(w*.27f,h*.16f,h*.05f,WHITE);
        d.circ(w*.78f,h*.12f,h*.045f,WHITE);d.circ(w*.83f,h*.10f,h*.06f,WHITE);
        d.circ(w*.10f,h*1.02f,h*.34f,0xFF2EAD33);d.circ(w*.92f,h*1.05f,h*.38f,0xFF24913A);
        d.rectf(w*.855f,h*.66f,w*.945f,h*.93f,0xFF2EAD33);d.outline(w*.845f,h*.62f,w*.955f,h*.70f,4.f,3.f,0xFF14532D);
        d.rectf(0,h*.93f,w,h,0xFFB5651D);
        for(float x=0;x<w;x+=w*.055f)d.outline(x,h*.93f,x+w*.055f,h,1.f,2.f,0xFF7A3E12);
    }else if(gTheme==3){ // Crash PS1: sun, jungle leaves and wooden crates
        d.circ(w*.88f,h*.15f,h*.09f,0xFFFFC53D);
        d.circ(w*.03f,h*.05f,h*.16f,0xFF14532D);d.circ(w*.13f,h*.02f,h*.13f,0xFF1E7A46);d.circ(w*.97f,h*.45f,h*.14f,0xFF14532D);
        for(int i=0;i<2;i++){float x=w*(.035f+i*.085f),y=h*.78f,sz=h*.15f;
            d.rectf(x,y,x+sz,y+sz,0xFFB5651D);d.outline(x,y,x+sz,y+sz,2.f,4.f,0xFF5B3413);
            d.outline(x+sz*.18f,y+sz*.18f,x+sz*.82f,y+sz*.82f,2.f,3.f,0xFF5B3413);}
    }else if(gTheme==4){ // Luigi: moon, dark hills, pipe and a little ghost
        d.circ(w*.88f,h*.15f,h*.085f,0xFFF5F3CE);d.circ(w*.855f,h*.13f,h*.07f,pal().bg1);
        d.circ(w*.08f,h*1.04f,h*.36f,0xFF0F3D27);d.circ(w*.94f,h*1.06f,h*.40f,0xFF0B2E1F);
        d.rectf(w*.045f,h*.70f,w*.125f,h*.93f,0xFF1E7A46);d.outline(w*.035f,h*.66f,w*.135f,h*.74f,4.f,3.f,0xFF0B2E1F);
        d.circ(w*.80f,h*.62f,h*.055f,WHITE);d.rectf(w*.80f-h*.055f,h*.62f,w*.80f+h*.055f,h*.72f,WHITE);
        d.circ(w*.782f,h*.61f,h*.010f,NAVY);d.circ(w*.818f,h*.61f,h*.010f,NAVY);
    }
}
static void background(Draw &d,State &s,float w,float h,long long now){
    Palette p=pal();
    d.rectf(0,0,w,h,p.dark);
    float tile=(float)clampi(s.cfg.pixel,16,96);
    float ox=std::fmod(now*.018f,tile),oy=std::fmod(now*.009f,tile);
    d.saveC();d.rotateC(-12.f,w*.5f,h*.5f);
    for(float y=-h*.7f-tile+oy;y<h*1.8f;y+=tile)
        for(float x=-w*.7f-tile+ox;x<w*1.8f;x+=tile){
            int a=(int)std::floor((x+w*.7f+tile-ox)/tile);
            int b=(int)std::floor((y+h*.7f+tile-oy)/tile);
            d.rectf(x,y,x+tile+1,y+tile+1,((a+b)&1)?p.bg1:p.bg2);
        }
    d.restoreC();
    d.saveC();d.skewC(-.42f,0);
    d.rectf(-w*.2f,h*.13f,w*.55f,h*.32f,p.accent);
    d.rectf(-w*.2f,h*.33f,w*.55f,h*.38f,p.accent2);
    d.rectf(w*.66f,h*.78f,w*1.22f,h*.91f,p.accent2);
    d.restoreC();
    themeDecor(d,w,h);
    if(s.cfg.crt){
        for(float y=0;y<h;y+=4.f)d.rectf(0,y,w,y+1.f,0x30000000);
        d.rectf(0,0,7,h,0x26000000);d.rectf(w-7,0,w,h,0x26000000);
        d.rectf(0,0,w,4,0x26000000);d.rectf(0,h-4,w,h,0x26000000);
    }
}
static void button(Draw &d,const std::string &label,float x,float y,float w,float h,bool selected,float sc){
    d.saveC();d.skewC(-.16f,0);
    d.rr(x+6*sc,y+7*sc,x+w+6*sc,y+h+7*sc,5*sc,0x99000000);
    d.rr(x,y,x+w,y+h,5*sc,selected?pal().selected:pal().panel);
    d.outline(x,y,x+w,y+h,5*sc,3*sc,selected?pal().dark:WHITE);d.restoreC();
    d.txt(label,x+23*sc,y+h*.65f,std::max(16.f,h*.43f),selected?pal().dark:WHITE);
    if(selected){d.saveC();d.skewC(-.16f,0);d.rectf(x-11*sc,y+h*.3f,x-4*sc,y+h*.7f,pal().accent2);d.restoreC();}
}
static void hint(Draw &d,const char *str,float w,float h,float sc){
    d.rr(w*.045f,h*.91f,w*.955f,h*.975f,4*sc,DARK);
    d.txt(str,w*.06f,h*.952f,12*sc,WHITE);
}
static void drawTitle(Draw &d,State &s,float w,float h,float sc){
    d.rr(w*.065f,h*.12f,w*.34f,h*.205f,5*sc,pal().accent);
    d.txt(tr(s,"EDICAO CLASSICA"),w*.085f,h*.185f,18*sc,pal().dark);
    d.txt("MANIA",w*.07f,h*.38f,70*sc,WHITE,true);
    d.txt("MENU",w*.07f,h*.55f,70*sc,WHITE,true);
    float bw=std::min(w*.42f,350*sc),bh=std::max(44*sc,h*.105f),gap=11*sc;
    float x=w-bw-w*.075f,y=h-h*.12f-(3*bh+2*gap);
    const char *names[]={"JOGAR","OPCOES","CREDITOS"};
    for(int i=0;i<3;i++)button(d,tr(s,names[i]),x,y+i*(bh+gap),bw,bh,s.mainIndex==i,sc);
    hint(d,tr(s,"SETA CIMA / BAIXO: ESCOLHER    ENTER: CONFIRMAR    ESC: VOLTAR").c_str(),w,h,sc);
}
static std::string valueText(const State &s,const Row &r){
    switch(r.type){
        case FPS:return tr(s,s.cfg.fps?"LIGADO":"DESLIGADO");
        case CAP:return s.cfg.cap?std::to_string(s.cfg.cap)+" Hz":"AUTO";
        case FPS_COLOR:{const char *v[]={"AMARELO","AZUL","VERDE","VERMELHO","BRANCO"};return tr(s,v[clampi(s.cfg.fpsColor,0,4)]);}
        case RENDER_SCALE:{switch(s.cfg.scale){case 50:return "0.5x";case 75:return "0.75x";case 100:return "1.0x";case 125:return "1.25x";case 150:return "1.5x";case 175:return "1.75x";default:return "2.0x";}}
        case CRT:return tr(s,s.cfg.crt?"LIGADO":"DESLIGADO");
        case PIXEL:return std::to_string(s.cfg.pixel)+" px";
        case SMOOTH:return s.cfg.smooth?tr(s,"LIGADO"):tr(s,"PIXEL PURO");
        case KEY:return s.waitingKey==r.index?tr(s,"APERTE A TECLA DESEJADA - ESC CANCELA"):keyName(s.cfg.keys[r.index]);
        case BUTTON_THEME:{const char *v[]={"XBOX","PLAYSTATION","SWITCH","CRASH PS1","LUIGI","MARIO"};return v[clampi(s.cfg.buttonTheme,0,5)];}
        case JOYSTICK:return s.cfg.joystick?"JOYSTICK":"D-PAD";
        case CONTROL_SIZE:return std::to_string(s.cfg.controlSize)+"%";
        case PAD_X:return std::to_string(s.cfg.padX);
        case PAD_Y:return std::to_string(s.cfg.padY);
        case BUTTONS_X:return std::to_string(s.cfg.buttonsX);
        case BUTTONS_Y:return std::to_string(s.cfg.buttonsY);
        case MENU_MUSIC:return tr(s,s.cfg.menuMusic?"LIGADO":"SILENCIADA");
        case MUSIC:return std::to_string(s.cfg.music)+"%";
        case SFX:return std::to_string(s.cfg.sfx)+"%";
        case LANGUAGE:{const char *v[]={"PORTUGUES","ENGLISH","ESPANOL"};return v[clampi(s.cfg.language,0,2)];}
        case TEXT_SIZE:return std::to_string(s.cfg.textSize)+"%";
        default:return "";
    }
}
static void drawOptions(Draw &d,State &s,float w,float h,float sc){
    d.txt(tr(s,"OPCOES"),w*.06f,h*.12f,43*sc,WHITE,true);
    const char *tabs[]={"GRAFICOS","CONTROLES","AUDIO","INTERFACE"};
    float gap=w*.009f,tw=(w*.88f-3*gap)/4.f,ty=h*.16f;
    for(int i=0;i<4;i++){float x=w*.06f+i*(tw+gap);d.rr(x,ty,x+tw,ty+h*.075f,5*sc,s.tab==i?pal().accent2:pal().panel);d.outline(x,ty,x+tw,ty+h*.075f,5*sc,2*sc,WHITE);d.txt(tr(s,tabs[i]),x+tw*.10f,ty+h*.052f,13*sc,WHITE);}
    auto all=rows(s);float y0=h*.265f,rh=std::max(29*sc,h*.078f),rg=3.5f*sc;
    int visible=std::max(1,(int)((h*.49f)/(rh+rg)));
    s.scroll=clampi(s.scroll,0,std::max(0,(int)all.size()-visible));
    if(s.optionIndex<s.scroll)s.scroll=s.optionIndex;if(s.optionIndex>=s.scroll+visible)s.scroll=s.optionIndex-visible+1;
    for(int i=s.scroll;i<(int)all.size()&&i<s.scroll+visible;i++){
        const Row &r=all[i];float y=y0+(i-s.scroll)*(rh+rg);bool sel=i==s.optionIndex;int ink=sel?pal().dark:WHITE;
        d.rr(w*.06f,y,w*.94f,y+rh,4*sc,sel?pal().selected:pal().panel);d.outline(w*.06f,y,w*.94f,y+rh,4*sc,1.5f*sc,sel?pal().dark:WHITE);
        d.txt(tr(s,r.name),w*.085f,y+rh*.67f,14.5f*sc*s.cfg.textSize/100.f,ink);
        std::string val=valueText(s,r);if(!val.empty())d.txt(val,w*.72f,y+rh*.67f,13.5f*sc*s.cfg.textSize/100.f,ink);
        if(r.type==MUSIC||r.type==SFX){int v=r.type==MUSIC?s.cfg.music:s.cfg.sfx;float bx=w*.81f,by=y+rh*.5f,bw=w*.105f;d.outline(bx,by-4*sc,bx+bw,by+4*sc,3*sc,1.5f*sc,ink);d.rr(bx+1.5f*sc,by-2.5f*sc,bx+(bw-1)*v/100.f,by+2.5f*sc,2*sc,ink);}
    }
    float backW=std::min(w*.28f,230*sc),backH=std::max(34*sc,h*.065f),backY=h*.815f;
    button(d,tr(s,"VOLTAR"),(w-backW)*.5f,backY,backW,backH,true,sc);
    const std::string help=s.waitingKey>=0?"APERTE A TECLA DESEJADA - ESC CANCELA":"SETAS: NAVEGAR    ESQUERDA / DIREITA: ALTERAR    ENTER: CONFIRMAR";
    hint(d,tr(s,help).c_str(),w,h,sc);
}
static void drawCredits(Draw &d,State &s,float w,float h,float sc){
    d.txt(tr(s,"CREDITOS"),w*.06f,h*.15f,46*sc,WHITE,true);
    float cw=std::min(w*.68f,560*sc),ch=h*.43f,x=(w-cw)*.5f,y=h*.26f;
    d.rr(x,y,x+cw,y+ch,12*sc,DARK);d.outline(x,y,x+cw,y+ch,12*sc,2*sc,WHITE);
    float av=std::min(ch-22*sc,100*sc),ax=x+22*sc,ay=y+(ch-av)*.5f;
    d.rr(ax-3*sc,ay-3*sc,ax+av+3*sc,ay+av+3*sc,8*sc,pal().accent);
    if(s.avatar)d.drawAvatar(s.avatar,ax,ay,ax+av,ay+av);
    else{d.rr(ax,ay,ax+av,ay+av,6*sc,BLUE1);d.txt("X",ax+av*.37f,ay+av*.67f,40*sc,WHITE);}
    float tx=ax+av+24*sc;
    d.txt("xevent38",tx,y+ch*.40f,27*sc,WHITE);
    d.txt(tr(s,"FEITO COM CHATGPT"),tx,y+ch*.61f,17*sc,pal().accent);
    d.txt(tr(s,"TOQUE NA FOTO PARA ABRIR O GITHUB"),tx,y+ch*.79f,11.5f*sc,WHITE);
    d.txt(tr(s,"Sonic e Sonic Mania pertencem a SEGA."),w*.5f-145*sc,h*.78f,13*sc,WHITE);
    d.txt(tr(s,"Menu e interface originais para este port Android."),w*.5f-170*sc,h*.82f,12*sc,WHITE);
    float bw=std::min(w*.34f,250*sc),bh=std::max(38*sc,h*.085f);
    button(d,tr(s,"VOLTAR"),(w-bw)*.5f,h*.855f,bw,bh,true,sc);
    hint(d,tr(s,"TOQUE NA FOTO PARA ABRIR O GITHUB").c_str(),w,h,sc);
}
static void draw(JNIEnv *env,jobject canvas,State &s,int width,int height,long long ms){
    float w=(float)width,h=(float)height;if(w<=0||h<=0)return;s.width=w;s.height=h;
    gTheme=clampi(s.cfg.buttonTheme,0,5);Draw d(env,canvas);float sc=scaleFor(w,h);background(d,s,w,h,ms);
    if(s.screen==TITLE)drawTitle(d,s,w,h,sc);
    else if(s.screen==OPTIONS)drawOptions(d,s,w,h,sc);
    else drawCredits(d,s,w,h,sc);
}
static void changeOption(State &s,const Row &r,int dir){
    switch(r.type){
        case FPS:s.cfg.fps=!s.cfg.fps;break;
        case CAP:{int vals[]={0,60,90,120,144,165,240},i=0;for(int n=0;n<7;n++)if(vals[n]==s.cfg.cap)i=n;s.cfg.cap=vals[(i+(dir>=0?1:6))%7];break;}
        case FPS_COLOR:s.cfg.fpsColor=(s.cfg.fpsColor+(dir>=0?1:4))%5;break;
        case RENDER_SCALE:{int vals[]={50,75,100,125,150,175,200},i=2;for(int n=0;n<7;n++)if(vals[n]==s.cfg.scale)i=n;
            i=clampi(i+(dir>=0?1:-1),0,6);s.cfg.scale=vals[i];break;}
        case CRT:s.cfg.crt=!s.cfg.crt;break;
        case PIXEL:s.cfg.pixel=clampi(s.cfg.pixel+(dir>=0?8:-8),16,96);break;
        case SMOOTH:s.cfg.smooth=!s.cfg.smooth;break;
        case KEY:s.waitingKey=r.index;break;
        case RESET_KEYS:{int k[]={0x26,0x28,0x25,0x27,0x5A,0x58,0x0D};for(int i=0;i<7;i++)s.cfg.keys[i]=k[i];break;}
        case MUSIC:s.cfg.music=clampi(s.cfg.music+(dir>=0?10:-10),0,100);break;
        case SFX:s.cfg.sfx=clampi(s.cfg.sfx+(dir>=0?10:-10),0,100);break;
        case BUTTON_THEME:s.cfg.buttonTheme=(s.cfg.buttonTheme+(dir>=0?1:5))%6;break;
        case JOYSTICK:s.cfg.joystick=!s.cfg.joystick;break;
        case CONTROL_SIZE:s.cfg.controlSize=clampi(s.cfg.controlSize+(dir>=0?10:-10),70,140);break;
        case PAD_X:s.cfg.padX=clampi(s.cfg.padX+(dir>=0?2:-2),-12,12);break;
        case PAD_Y:s.cfg.padY=clampi(s.cfg.padY+(dir>=0?2:-2),-12,12);break;
        case BUTTONS_X:s.cfg.buttonsX=clampi(s.cfg.buttonsX+(dir>=0?2:-2),-12,12);break;
        case BUTTONS_Y:s.cfg.buttonsY=clampi(s.cfg.buttonsY+(dir>=0?2:-2),-12,12);break;
        case RESET_TOUCH:s.cfg.controlSize=100;s.cfg.padX=s.cfg.padY=s.cfg.buttonsX=s.cfg.buttonsY=0;break;
        case MENU_MUSIC:s.cfg.menuMusic=!s.cfg.menuMusic;break;
        case LANGUAGE:s.cfg.language=(s.cfg.language+(dir>=0?1:2))%3;break;
        case TEXT_SIZE:s.cfg.textSize=clampi(s.cfg.textSize+(dir>=0?5:-5),80,120);break;
    }
}
static int confirmMain(State &s){
    if(s.mainIndex==0)return START_GAME;
    if(s.mainIndex==1){s.screen=OPTIONS;s.optionIndex=0;s.tab=0;s.scroll=0;}
    else if(s.mainIndex==2)s.screen=CREDITS;
    return NONE;
}
static int key(State &s,int k){
    if(s.waitingKey>=0){
        if(k==0x1B){s.waitingKey=-1;return NONE;}
        for(int i=0;i<7;i++)if(i!=s.waitingKey&&s.cfg.keys[i]==k)s.cfg.keys[i]=s.cfg.keys[s.waitingKey];
        s.cfg.keys[s.waitingKey]=k;s.waitingKey=-1;return NONE;
    }
    if(k==0x1B){if(s.screen!=TITLE){s.screen=TITLE;s.mainIndex=1;}return NONE;}
    if(s.screen==TITLE){
        if(k==0x26)s.mainIndex=(s.mainIndex+2)%3;
        else if(k==0x28)s.mainIndex=(s.mainIndex+1)%3;
        else if(k==0x0D||k==0x20)return confirmMain(s);
        return NONE;
    }
    if(s.screen==CREDITS){if(k==0x0D||k==0x20)return OPEN_GITHUB;return NONE;}
    auto all=rows(s);if(all.empty())return NONE;
    if(k==0x26)s.optionIndex=(s.optionIndex+(int)all.size()-1)%(int)all.size();
    else if(k==0x28)s.optionIndex=(s.optionIndex+1)%(int)all.size();
    else if(k==0x25||k==0x27||k==0x0D||k==0x20)changeOption(s,all[s.optionIndex],k==0x25?-1:1);
    return NONE;
}
static int touch(State &s,int action,float x,float y){
    if(s.width<=0||s.height<=0)return NONE;
    float w=s.width,h=s.height,sc=scaleFor(w,h);
    if(action==0){s.touchStartY=y;s.touchStartScroll=s.scroll;s.touchMoved=false;return NONE;}
    if(action==2&&s.screen==OPTIONS&&s.touchStartY>=h*.25f&&s.touchStartY<h*.80f){
        float rh=std::max(29*sc,h*.078f),rg=3.5f*sc;
        int visible=std::max(1,(int)((h*.49f)/(rh+rg)));
        int delta=(int)std::round((s.touchStartY-y)/(rh+rg));
        if(delta!=0){
            auto all=rows(s);
            s.scroll=clampi(s.touchStartScroll+delta,0,std::max(0,(int)all.size()-visible));
            s.optionIndex=clampi(s.optionIndex,s.scroll,std::min((int)all.size()-1,s.scroll+visible-1));
            s.touchMoved=true;
        }
        return NONE;
    }
    if(action!=1)return NONE;
    if(s.touchMoved){s.touchMoved=false;return -1;}
    if(s.screen==TITLE){
        float bw=std::min(w*.42f,350*sc),bh=std::max(44*sc,h*.105f),gap=11*sc;
        float bx=w-bw-w*.075f,by=h-h*.12f-(3*bh+2*gap);
        for(int i=0;i<3;i++){float top=by+i*(bh+gap);
            if(x>=bx-12*sc&&x<=bx+bw+12*sc&&y>=top-4*sc&&y<=top+bh+4*sc){s.mainIndex=i;return confirmMain(s);}}
        return NONE;
    }
    if(s.screen==CREDITS){
        float cw=std::min(w*.68f,560*sc),ch=h*.43f,cx=(w-cw)*.5f,cy=h*.26f;
        if(x>=cx&&x<=cx+cw&&y>=cy&&y<=cy+ch)return OPEN_GITHUB;
        if(y>=h*.83f){s.screen=TITLE;s.mainIndex=2;}return NONE;
    }
    float ty=h*.16f,gap=w*.009f,tw=(w*.88f-3*gap)/4.f;
    if(y>=ty&&y<=ty+h*.09f){for(int n=0;n<4;n++){float left=w*.06f+n*(tw+gap);if(x>=left&&x<=left+tw){s.tab=n;s.optionIndex=0;s.scroll=0;return NONE;}}}
    float backY=h*.815f,backW=std::min(w*.28f,230*sc),backH=std::max(34*sc,h*.065f);
    if(y>=backY-5*sc&&y<=backY+backH+5*sc){s.screen=TITLE;s.mainIndex=1;return NONE;}
    auto all=rows(s);float y0=h*.265f,rh=std::max(29*sc,h*.078f),rg=3.5f*sc;
    int visible=std::max(1,(int)((h*.49f)/(rh+rg)));s.scroll=clampi(s.scroll,0,std::max(0,(int)all.size()-visible));
    int i=s.scroll+(int)((y-y0)/(rh+rg));
    if(y>=y0&&i>=s.scroll&&i<(int)all.size()&&i<s.scroll+visible){s.optionIndex=i;const Row &r=all[i];if(r.type==KEY||r.type==RESET_KEYS||r.type==RESET_TOUCH)changeOption(s,r,1);else changeOption(s,r,x<w*.5f?-1:1);}
    return NONE;
}
static jstring settingsJson(JNIEnv *env,const State &s){
    std::ostringstream o;o<<"{\"fps\":"<<(s.cfg.fps?"true":"false")
    <<",\"cap\":"<<s.cfg.cap<<",\"scale\":"<<s.cfg.scale<<",\"crt\":"<<(s.cfg.crt?"true":"false")
    <<",\"px\":"<<s.cfg.pixel<<",\"smooth\":"<<(s.cfg.smooth?"true":"false")
    <<",\"music\":"<<s.cfg.music<<",\"sfx\":"<<s.cfg.sfx<<",\"language\":"<<s.cfg.language
    <<",\"buttonTheme\":"<<s.cfg.buttonTheme<<",\"controlSize\":"<<s.cfg.controlSize
    <<",\"padX\":"<<s.cfg.padX<<",\"padY\":"<<s.cfg.padY<<",\"buttonsX\":"<<s.cfg.buttonsX<<",\"buttonsY\":"<<s.cfg.buttonsY
    <<",\"joystick\":"<<(s.cfg.joystick?"true":"false")<<",\"fpsColor\":"<<s.cfg.fpsColor
    <<",\"menuMusic\":"<<(s.cfg.menuMusic?"true":"false")<<",\"textSize\":"<<s.cfg.textSize<<",\"keys\":[";
    for(int i=0;i<7;i++){if(i)o<<",";o<<s.cfg.keys[i];}o<<"]}";return env->NewStringUTF(o.str().c_str());
}
} // namespace ManiaMenu

using namespace ManiaMenu;
extern "C" JNIEXPORT jlong JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeCreate(JNIEnv*,jclass){
    return reinterpret_cast<jlong>(new State());
}
extern "C" JNIEXPORT void JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeDestroy(JNIEnv *e,jclass,jlong h){
    State *s=reinterpret_cast<State*>(h);if(!s)return;if(s->avatar)e->DeleteGlobalRef(s->avatar);delete s;
}
extern "C" JNIEXPORT void JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeDraw(JNIEnv *e,jclass,jlong h,jobject c,jint w,jint he,jlong ms){
    State *s=reinterpret_cast<State*>(h);if(s&&c)draw(e,c,*s,w,he,ms);
}
extern "C" JNIEXPORT jint JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeTouch(JNIEnv*,jclass,jlong h,jint a,jfloat x,jfloat y){
    State *s=reinterpret_cast<State*>(h);return s?touch(*s,a,x,y):NONE;
}
extern "C" JNIEXPORT jint JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeKey(JNIEnv*,jclass,jlong h,jint k){
    State *s=reinterpret_cast<State*>(h);return s?key(*s,k):NONE;
}
extern "C" JNIEXPORT jstring JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeSettings(JNIEnv *e,jclass,jlong h){
    State *s=reinterpret_cast<State*>(h);return s?settingsJson(e,*s):e->NewStringUTF("{}");
}
extern "C" JNIEXPORT jboolean JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeGetFPSVisible(JNIEnv*,jclass,jlong h){
    State *s=reinterpret_cast<State*>(h);return (s && s->cfg.fps)?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeSetSettings(JNIEnv *e,jclass,jlong h,
        jboolean fps,jint cap,jint scale,jboolean crt,jint pixel,jboolean smooth,jint music,jint sfx,jintArray keys,
        jint language,jint buttonTheme,jint controlSize,jint padX,jint padY,jint buttonsX,jint buttonsY,jboolean joystick,jint fpsColor,jboolean menuMusic,jint textSize){
    State *s=reinterpret_cast<State*>(h);if(!s)return;
    s->cfg.fps=fps==JNI_TRUE;s->cfg.cap=(cap==0||cap==60||cap==90||cap==120||cap==144||cap==165||cap==240)?cap:0;
    s->cfg.scale=clampi(scale,50,200);s->cfg.crt=crt==JNI_TRUE;s->cfg.pixel=clampi(pixel,16,96);s->cfg.smooth=smooth==JNI_TRUE;
    s->cfg.music=clampi(music,0,100);s->cfg.sfx=clampi(sfx,0,100);s->cfg.language=clampi(language,0,2);
    s->cfg.buttonTheme=clampi(buttonTheme,0,5);s->cfg.controlSize=clampi(controlSize,70,140);
    s->cfg.padX=clampi(padX,-12,12);s->cfg.padY=clampi(padY,-12,12);s->cfg.buttonsX=clampi(buttonsX,-12,12);s->cfg.buttonsY=clampi(buttonsY,-12,12);
    s->cfg.joystick=joystick==JNI_TRUE;s->cfg.fpsColor=clampi(fpsColor,0,4);s->cfg.menuMusic=menuMusic==JNI_TRUE;s->cfg.textSize=clampi(textSize,80,120);
    if(keys&&e->GetArrayLength(keys)>=7){jint k[7];e->GetIntArrayRegion(keys,0,7,k);for(int i=0;i<7;i++)s->cfg.keys[i]=k[i];}
}
extern "C" JNIEXPORT void JNICALL Java_org_rems_rsdkv5_ClassicMenu_nativeSetAvatar(JNIEnv *e,jclass,jlong h,jobject bitmap){
    State *s=reinterpret_cast<State*>(h);if(!s||!bitmap)return;
    if(s->avatar)e->DeleteGlobalRef(s->avatar);s->avatar=e->NewGlobalRef(bitmap);
}

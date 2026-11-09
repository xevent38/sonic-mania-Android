#!/usr/bin/env python3
from pathlib import Path
import sys
if len(sys.argv)!=2: raise SystemExit("usage: patch_touch_mod.py PATH_TO_RSDKv5-Example-Mods")
player=Path(sys.argv[1])/"ManiaTouchControls/ManiaTouchControls/Objects/Player.c"
s=player.read_text()
marker="ObjectPlayer *Player;\nModObjectPlayer *Mod_Player;\n"
if "Xbox-style virtual controls" not in s:
 add=marker+"""
// Xbox-style virtual controls; coordinates match VirtualControlsView.java.
static bool32 touchBPrev, touchXPrev, touchYPrev, touchLBPrev, touchRBPrev;
static bool32 XboxTouch(float x,float y) {
 int32 cx=(int32)(ScreenInfo->size.x*x), cy=(int32)(ScreenInfo->size.y*y);
 int32 rx=(int32)(ScreenInfo->size.x*0.045f), ry=(int32)(ScreenInfo->size.y*0.075f);
 return CheckTouchRect(cx-rx,cy-ry,cx+rx,cy+ry,NULL,NULL)>=0;
}
"""
 if marker not in s: raise SystemExit("Player.c globals insertion point not found")
 s=s.replace(marker,add,1)
s=s.replace("if (CheckTouchRect(jumpX, jumpY, ScreenInfo->size.x, ScreenInfo->size.y, NULL, NULL) >= 0) {","if (XboxTouch(0.84f,0.91f)) {",1)
needle="        bool32 touchedPause = false;\n"
if "bool32 touchB = XboxTouch" not in s:
 block="""        // Independent Xbox face and shoulder inputs.
        bool32 touchB=XboxTouch(0.94f,0.79f), touchX=XboxTouch(0.74f,0.79f);
        bool32 touchY=XboxTouch(0.84f,0.66f), touchLB=XboxTouch(0.70f,0.56f), touchRB=XboxTouch(0.96f,0.56f);
        if(touchB){ControllerInfo->keyB.down|=true;controller->keyB.down=true;if(!touchBPrev){ControllerInfo->keyB.press|=true;controller->keyB.press=true;}}
        if(touchX){ControllerInfo->keyX.down|=true;controller->keyX.down=true;if(!touchXPrev){ControllerInfo->keyX.press|=true;controller->keyX.press=true;}}
        if(touchY){ControllerInfo->keyY.down|=true;controller->keyY.down=true;if(!touchYPrev){ControllerInfo->keyY.press|=true;controller->keyY.press=true;}}
        if(touchLB){ControllerInfo->keyC.down|=true;controller->keyC.down=true;if(!touchLBPrev){ControllerInfo->keyC.press|=true;controller->keyC.press=true;}}
        if(touchRB){ControllerInfo->keyZ.down|=true;controller->keyZ.down=true;if(!touchRBPrev){ControllerInfo->keyZ.press|=true;controller->keyZ.press=true;}}
        touchBPrev=touchB;touchXPrev=touchX;touchYPrev=touchY;touchLBPrev=touchLB;touchRBPrev=touchRB;

"""
 if needle not in s: raise SystemExit("Player_Input insertion point not found")
 s=s.replace(needle,block+needle,1)
s=s.replace("if (CheckTouchPause()) {","if (XboxTouch(0.84f,0.98f) || CheckTouchPause()) {",1)
player.write_text(s)
print("Patched ManiaTouchControls Player.c")

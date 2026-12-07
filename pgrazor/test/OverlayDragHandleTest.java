package dev.pgrazor;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

public final class OverlayDragHandleTest {
    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static void event(View view,int action,int x,int y){
        require(view.send(new MotionEvent(action,x,y)),"handle did not consume gesture");
    }
    public static void main(String[] args){
        ViewGroup parent=new ViewGroup();
        View overlay=new View(),gear=new View();
        overlay.setX(10);overlay.setY(12);
        OverlayDrag drag=OverlayDrag.attachHandle(parent,overlay,gear,"nearby");
        require(!overlay.hasTouchListener()&&gear.hasTouchListener(),"only gear owns the drag listener");
        event(gear,MotionEvent.ACTION_DOWN,30,30);
        event(gear,MotionEvent.ACTION_MOVE,32,32);
        event(gear,MotionEvent.ACTION_UP,32,32);
        require(gear.clicks==1&&overlay.getX()==10&&overlay.getY()==12,"gear tap must not move the panel");
        event(gear,MotionEvent.ACTION_DOWN,30,30);
        event(gear,MotionEvent.ACTION_MOVE,60,70);
        event(gear,MotionEvent.ACTION_UP,60,70);
        require(gear.clicks==1&&overlay.getX()==40&&overlay.getY()==52,"gear drag moves panel without opening settings");
        drag.detach();
        require(!gear.hasTouchListener(),"detach removes the listener from the gear");
        OverlayDrag original=OverlayDrag.attach(parent,overlay,"another-overlay");
        event(overlay,MotionEvent.ACTION_DOWN,30,30);
        event(overlay,MotionEvent.ACTION_UP,30,30);
        require(overlay.clicks==1,"existing single-view overlays still receive clicks");
        original.detach();
    }
}

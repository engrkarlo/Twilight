package com.siberanka.twilight.dialog;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DynamicScreenTest {
    @Test void variableCountsAndEveryIndex() {
        for(int size=0;size<=33;size++){
            var entries=new ArrayList<DynamicScreen.Entry>();
            for(int i=0;i<size;i++)entries.add(new DynamicScreen.Entry("Item "+i,i%2==0?"textures/items/apple":null,"Preview"));
            var first=new DynamicScreen("Catalog",entries,0,-1);
            var current=first;
            for(int page=0;page<first.pages();page++){
                var screen=current;
                int count=Math.min(4,size-page*4);
                assertEquals(count+3,screen.buttons().size());
                assertEquals("Twilight Lab P5 Grid "+count,screen.title(DynamicScreen.Mode.GRAPHICAL));
                assertEquals("Twilight Lab P5 Safe Grid "+count,screen.title(DynamicScreen.Mode.FRAMED));
                for(int i=0;i<count;i++){
                    assertEquals(entries.get(page*4+i).label(),screen.buttons().get(i).label());
                    assertEquals(entries.get(page*4+i).image(),screen.buttons().get(i).image());
                    var detail=screen.select(i);
                    assertEquals(page*4+i,detail.detail());
                    assertEquals("Twilight Lab P5 Detail",detail.title(DynamicScreen.Mode.GRAPHICAL));
                    assertEquals(screen,detail.select(0));
                    assertNull(detail.select(1));
                }
                assertEquals(Math.floorMod(page-1,first.pages()),screen.select(count).page());
                assertNull(screen.select(count+2));
                assertThrows(IllegalArgumentException.class,()->screen.select(-1));
                assertThrows(IllegalArgumentException.class,()->screen.select(count+3));
                current=screen.select(count+1);
            }
            assertEquals(first,current);
        }
    }
    @Test void immutableAndPlayerSpecific(){
        var a=DynamicScreen.fixture(new UUID(0,0),"default");
        var b=DynamicScreen.fixture(new UUID(0,1),"default");
        assertNotEquals(a.entries(),b.entries());
        assertEquals(9,a.entries().size());
        assertEquals(6,DynamicScreen.fixture(new UUID(0,0),"alt").entries().size());
        assertEquals(0,DynamicScreen.fixture(new UUID(0,0),"empty").entries().size());
        assertThrows(UnsupportedOperationException.class,()->a.entries().clear());
        assertThrows(IllegalArgumentException.class,()->new DynamicScreen.Entry("x","https://bad","x"));
        assertThrows(IllegalArgumentException.class,()->new DynamicScreen("x",List.of(),1,-1));
        assertEquals("Twilight Lab P5 Native",a.title(DynamicScreen.Mode.NATIVE));
    }
}

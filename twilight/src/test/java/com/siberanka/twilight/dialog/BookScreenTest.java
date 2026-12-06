package com.siberanka.twilight.dialog;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BookScreenTest {
    @Test void pagesWrapAndDetailsReturnToOrigin(){
        var first=BookScreen.first();
        assertEquals("Twilight Lab P4 Page 1",first.title(false));
        assertEquals("Twilight Lab P4 Safe Page 1",first.title(true));
        for(int page=0;page<2;page++){
            var screen=new BookScreen(page,-1);
            assertEquals(7,screen.labels().size());
            for(int index=0;index<4;index++){
                var details=screen.select(index);
                assertEquals(page*4+index,details.recipe());
                assertEquals("Twilight Lab P4 Detail "+(page*4+index),details.title(false));
                assertEquals(screen,details.select(0));
                assertNull(details.select(1));
            }
            assertEquals(new BookScreen(1-page,-1),screen.select(4));
            assertEquals(new BookScreen(1-page,-1),screen.select(5));
            assertNull(screen.select(6));
            assertThrows(IllegalArgumentException.class,()->screen.select(7));
        }
    }
    @Test void invalidStatesAreRejected(){
        assertThrows(IllegalArgumentException.class,()->new BookScreen(1,0));
        assertThrows(IllegalArgumentException.class,()->new BookScreen(0,8));
        assertThrows(IllegalArgumentException.class,()->BookScreen.first().select(-1));
    }
}

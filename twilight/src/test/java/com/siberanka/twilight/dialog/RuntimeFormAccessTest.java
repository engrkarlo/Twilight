package com.siberanka.twilight.dialog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.tools.ToolProvider;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class RuntimeFormAccessTest {
    @TempDir Path root;

    @Test void usesApiOwnedFormClassesEvenWithIdenticalNamesInAnotherLoader() throws Exception {
        Map<String,String> sources=Map.of(
            "org/geysermc/cumulus/form/Form.java","package org.geysermc.cumulus.form; public interface Form {}",
            "org/geysermc/cumulus/util/FormImage.java","package org.geysermc.cumulus.util; public interface FormImage { enum Type { PATH } }",
            "org/geysermc/cumulus/response/SimpleFormResponse.java","package org.geysermc.cumulus.response; public interface SimpleFormResponse { int clickedButtonId(); }",
            "org/geysermc/cumulus/form/SimpleForm.java","""
                package org.geysermc.cumulus.form;
                import java.util.function.Consumer;
                import org.geysermc.cumulus.response.SimpleFormResponse;
                import org.geysermc.cumulus.util.FormImage;
                public interface SimpleForm extends Form {
                    static Builder builder(){return new B();}
                    interface Builder {
                        Builder title(String title);
                        Builder content(String content);
                        Builder button(String text);
                        Builder button(String text, FormImage.Type type,String image);
                        Builder validResultHandler(Consumer<SimpleFormResponse> callback);
                        Builder closedOrInvalidResultHandler(Runnable callback);
                        SimpleForm build();
                    }
                    class B implements Builder,SimpleForm {
                        public String image;
                        public java.util.List<String> labels=new java.util.ArrayList<>();
                        public Consumer<SimpleFormResponse> callback;
                        public Runnable closed;
                        public Builder title(String title){return this;}
                        public Builder content(String content){return this;}
                        public Builder button(String text){labels.add(text);return this;}
                        public Builder button(String text,FormImage.Type type,String image){this.image=image;labels.add(text);return this;}
                        public Builder validResultHandler(Consumer<SimpleFormResponse> callback){this.callback=callback;return this;}
                        public Builder closedOrInvalidResultHandler(Runnable callback){this.closed=callback;return this;}
                        public SimpleForm build(){return this;}
                    }
                }
                """,
            "fixture/Api.java","""
                package fixture;
                import java.util.UUID;
                import org.geysermc.cumulus.form.Form;
                import org.geysermc.cumulus.form.SimpleForm;
                public class Api {
                    public String image;
                    public boolean accept=true;
                    public boolean cancel=false;
                    public int selection=0;
                    public java.util.List<String> labels;
                    public boolean sendForm(UUID uuid,Form form){
                        var b=(SimpleForm.B)form; image=b.image;labels=b.labels;
                        if(!accept)return false;
                        if(cancel)b.closed.run(); else b.callback.accept(()->selection);
                        return true;
                    }
                }
                """);
        Path classes=Files.createDirectory(root.resolve("classes"));
        var args=new ArrayList<String>();args.add("-d");args.add(classes.toString());
        for(var entry:sources.entrySet()){
            Path file=root.resolve(entry.getKey());Files.createDirectories(file.getParent());Files.writeString(file,entry.getValue());args.add(file.toString());
        }
        assertEquals(0,ToolProvider.getSystemJavaCompiler().run(null,null,null,args.toArray(String[]::new)));
        var urls=new java.net.URL[]{classes.toUri().toURL()};
        try(var apiLoader=new URLClassLoader(urls,ClassLoader.getPlatformClassLoader());
            var otherLoader=new URLClassLoader(urls,ClassLoader.getPlatformClassLoader())){
            assertNotSame(apiLoader.loadClass("org.geysermc.cumulus.form.Form"),otherLoader.loadClass("org.geysermc.cumulus.form.Form"));
            Class<?> type=apiLoader.loadClass("fixture.Api");
            Object api=type.getConstructor().newInstance();
            AtomicInteger clicked=new AtomicInteger(-1),closed=new AtomicInteger();
            UUID uuid=UUID.randomUUID();
            assertTrue(RuntimeFormAccess.send(type,api,uuid,"Native","Test",null,clicked::set,closed::incrementAndGet,t->fail(t)));
            assertEquals(0,clicked.get());
            assertNull(type.getField("image").get(api));
            assertTrue(RuntimeFormAccess.send(type,api,uuid,"Icon","Test","textures/example",clicked::set,closed::incrementAndGet,t->fail(t)));
            assertEquals("textures/example",type.getField("image").get(api));
            var labels=java.util.List.of("Tomato","Cornbread","Fried Rice","Carrot Cake","Previous","Next","Done");
            var buttons=labels.stream().map(label->new RuntimeFormAccess.Button(label,null)).toList();
            for(int i=0;i<labels.size();i++){
                type.getField("selection").setInt(api,i);
                assertTrue(RuntimeFormAccess.sendButtons(type,api,uuid,"Layout","Test",buttons,clicked::set,closed::incrementAndGet,t->fail(t)));
                assertEquals(i,clicked.get());
                assertEquals(labels,type.getField("labels").get(api));
            }
            type.getField("cancel").setBoolean(api,true);
            clicked.set(-1);
            assertTrue(RuntimeFormAccess.send(type,api,uuid,"Close","Test",null,clicked::set,closed::incrementAndGet,t->fail(t)));
            assertEquals(1,closed.get());assertEquals(-1,clicked.get());
            type.getField("accept").setBoolean(api,false);
            assertFalse(RuntimeFormAccess.send(type,api,uuid,"Rejected","Test",null,clicked::set,closed::incrementAndGet,t->fail(t)));
            assertEquals(1,closed.get());assertEquals(-1,clicked.get());
        }
    }
}

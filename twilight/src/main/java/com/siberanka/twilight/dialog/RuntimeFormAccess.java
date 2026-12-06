/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Resolve the form type from the actual Geyser API signature, not the caller's class loader.
 * Paper/Floodgate can expose distinct copies of Cumulus with identical binary names. */
final class RuntimeFormAccess {
    private RuntimeFormAccess(){}
    record Button(String label,String image) {}
    static boolean send(Class<?> apiType,Object api,UUID uuid,String title,String content,String image,
                        IntConsumer selected,Runnable closed,Consumer<Throwable> callbackFailure)
            throws ReflectiveOperationException {
        return sendButtons(apiType,api,uuid,title,content,java.util.List.of(new Button("Done",image)),selected,closed,callbackFailure);
    }
    static boolean sendButtons(Class<?> apiType,Object api,UUID uuid,String title,String content,java.util.List<Button> buttons,
                        IntConsumer selected,Runnable closed,Consumer<Throwable> callbackFailure)
            throws ReflectiveOperationException {
        if(buttons.isEmpty()||buttons.size()>192)throw new IllegalArgumentException("Invalid form button count");
        Method send=null;
        for(Method method:apiType.getMethods()){
            Class<?>[] parameters=method.getParameterTypes();
            if(method.getName().equals("sendForm") && parameters.length==2 &&
                    parameters[0]==UUID.class && parameters[1].getName().equals("org.geysermc.cumulus.form.Form")
                    && method.getReturnType()==boolean.class){
                send=method;
                break;
            }
        }
        if(send==null)throw new NoSuchMethodException("GeyserApi.sendForm(UUID, Form)");
        Class<?> formType=send.getParameterTypes()[1];
        ClassLoader loader=formType.getClassLoader();
        Class<?> simple=Class.forName("org.geysermc.cumulus.form.SimpleForm",true,loader);
        Class<?> builder=Class.forName("org.geysermc.cumulus.form.SimpleForm$Builder",true,loader);
        Class<?> response=Class.forName("org.geysermc.cumulus.response.SimpleFormResponse",true,loader);
        Method clicked=response.getMethod("clickedButtonId");
        Object value=simple.getMethod("builder").invoke(null);
        builder.getMethod("title",String.class).invoke(value,title);
        builder.getMethod("content",String.class).invoke(value,content);
        for(Button button:buttons){
            if(button.image()==null)builder.getMethod("button",String.class).invoke(value,button.label());
            else{
                Class<?> imageType=Class.forName("org.geysermc.cumulus.util.FormImage$Type",true,loader);
                Object path=imageType.getField("PATH").get(null);
                builder.getMethod("button",String.class,imageType,String.class).invoke(value,button.label(),path,button.image());
            }
        }
        Consumer<Object> result=raw->{
            try{selected.accept(((Number)clicked.invoke(raw)).intValue());}
            catch(ReflectiveOperationException|RuntimeException|LinkageError failure){callbackFailure.accept(failure);}
        };
        builder.getMethod("validResultHandler",Consumer.class).invoke(value,result);
        builder.getMethod("closedOrInvalidResultHandler",Runnable.class).invoke(value,closed);
        Object form=builder.getMethod("build").invoke(value);
        if(!formType.isInstance(form))throw new IllegalStateException("Form builder returned an incompatible class");
        return Boolean.TRUE.equals(send.invoke(api,uuid,form));
    }
}

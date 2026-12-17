# Riptide with custom tridents (1.0.6-dev-2)

> Türkçe: [aşağıda](#türkçe)

## What was wrong

A custom trident (an item of ItemsAdder, Nexo, Oraxen, CraftEngine or a datapack whose base item is
`minecraft:trident`) reaches Bedrock as a Geyser custom item. Riptide is hardcoded in the Bedrock client's
`minecraft:trident`: the client launches itself only with that item, and a custom item cannot opt in with
components. The Java server still runs Riptide and sets the spin attack flag, which Geyser turns into the spin
pose. In rain or water a Bedrock player using such a trident therefore only spun in place. The Java server sends no
launch velocity either, because the Java client simulates the push itself.

## What Twilight does now

`GeyserCustomRiptide` (shared core, used by `Twilight.jar` with Geyser-Spigot and by `TwilightProxy.jar` with Geyser
on a proxy) runs after Geyser translates the entity data packet. When the spin attack of the session's own player
starts, the first trident with Riptide in the main hand, then the off hand, is a Java trident, and Geyser sends it
as a Bedrock item other than `minecraft:trident`, Twilight sends a motion packet with the launch Java computes:
the look direction times `3 * (1 + level) / 4` blocks per tick (1.5, 2.25 and 3.0 for Riptide I to III).

The Riptide level and the "is it a custom item" check both come from the Bedrock item that Geyser builds for the
held trident: its `ench` list (Riptide is Bedrock enchantment 30) and its item identifier. Twilight does not call
Geyser's enchantment helpers or registries, which differ between Geyser builds (an early version that did threw
`NoSuchMethodError` on newer builds). An enchantment applied in an anvil, from a loot table or by a plugin is read
the same way.

Tridents without Riptide, thrown tridents, other players and every Geyser packet stay as they were. A vanilla
trident is launched only when its Bedrock client did not start the spin attack itself (see "Water"). A failure is logged once and leaves the player spinning as before. `/twilight diagnose` lists the layer as
"custom trident riptide". There is no setting and no pack rebuild.

## Water

In water neither a vanilla nor a custom trident propelled the player. Twilight has no water or swimming movement
code, and the Geyser spin attack and input handling I read has none that depends on water (the swimming pose only
outranks the spin pose), so the cause is not in the pack compiler. I did not read all of Geyser's movement code. Geyser's tracker lists the same for
vanilla tridents on Geyser 2.12.1 with Bedrock 26.65 (issue 6939, open), which means the Bedrock client does not
always launch itself. What Twilight can see is the order of events: a client that launches itself sets the spin
attack flag (`START_SPIN_ATTACK`) before the Java server answers, while the Java server's own flag arrives with the
entity data. So the bridge launches whenever the spin attack starts with the Java server's entity data, whatever the
trident: a client that already started it is not pushed again, and one that did not (custom item, or a vanilla one
that fails) gets the launch. The first five launches of a run are logged as "Riptide launch sent", with the level,
the trident kind and whether the player was swimming.

Not confirmed in game yet: that this fixes water, and that no client is pushed twice. If it is pushed twice or water
still fails, the logged lines say what the bridge saw.

## Limits

- Java lifts a grounded player by 1.2 blocks before the launch; Twilight sends the launch only.
- The strength is vanilla's formula; a datapack that changes the Riptide enchantment is not read.

## Tested

In game on Geyser-Spigot with a Bedrock client in rain: a custom trident with an anvil-applied Riptide enchantment
propels the player and turns them toward the throw direction like a vanilla Riptide trident. The proxy build shares
the code; it is not yet tested in game. Unit tests cover the launch numbers (`RiptideLaunchTest`).

## Türkçe

### Ne bozuktu

Özel bir trident (tabanı `minecraft:trident` olan ItemsAdder, Nexo, Oraxen, CraftEngine eşyası veya datapack
eşyası) Bedrock'a Geyser özel eşyası olarak gider. Riptide, Bedrock istemcisinin `minecraft:trident` eşyasında
sabit kodludur: istemci yalnızca bu eşyayla kendini fırlatır, özel eşya bileşenlerle buna katılamaz. Java sunucusu
Riptide'ı yine çalıştırır ve dönme saldırısı bayrağını ayarlar; Geyser bunu dönme duruşuna çevirir. Bu yüzden
yağmurda veya suda böyle bir trident kullanan Bedrock oyuncusu yalnızca olduğu yerde dönüyordu. Java sunucusu
fırlatma hızını da göndermez, çünkü Java istemcisi itmeyi kendisi hesaplar.

### Twilight şimdi ne yapıyor

`GeyserCustomRiptide` (ortak çekirdek; Geyser-Spigot ile `Twilight.jar`, proxy'deki Geyser ile
`TwilightProxy.jar` kullanır) Geyser varlık verisi paketini çevirdikten sonra çalışır. Oturumun kendi oyuncusunun
dönme saldırısı başladığında, ana elde (sonra yan elde) Riptide'lı ilk trident bir Java trident'i ise ve Geyser onu
`minecraft:trident` dışında bir Bedrock eşyası olarak gönderiyorsa, Twilight Java'nın hesapladığı fırlatmayı hareket
paketi olarak gönderir: bakış yönü çarpı tick başına `3 * (1 + seviye) / 4` blok (Riptide I-III için 1,5, 2,25 ve
3,0).

Riptide seviyesi ve "özel eşya mı" denetimi, Geyser'ın tutulan trident için oluşturduğu Bedrock eşyasından gelir:
`ench` listesi (Riptide'ın Bedrock büyü numarası 30) ve eşya kimliği. Twilight, Geyser sürümleri arasında değişen
büyü yardımcılarını veya kayıt defterlerini çağırmaz (bunu yapan ilk sürüm yeni sürümlerde `NoSuchMethodError`
veriyordu). Örste, ganimet tablosundan veya eklentiyle uygulanan büyü de aynı şekilde okunur.

Vanilla trident'ler, Riptide'sız trident'ler, atılan trident'ler, diğer oyuncular ve Geyser'ın tüm paketleri
olduğu gibi kalır. Hata bir kez günlüğe yazılır ve oyuncu eskisi gibi döner. `/twilight diagnose` katmanı "custom
trident riptide" olarak listeler. Ayar ve paket yeniden derlemesi yoktur.

### Su

Suda ne vanilla ne de özel trident oyuncuyu fırlatıyordu. Twilight'ta su veya yüzme hareket kodu yoktur; okuduğum
Geyser dönme saldırısı ve girdi kodunda da suya bağlı bir şey yoktur (yüzme duruşu yalnızca dönme duruşundan önce
gelir); bu yüzden neden paket derleyicide değildir. Geyser'ın tüm hareket kodunu okumadım. Geyser'ın takipçisi, Geyser 2.12.1
ve Bedrock 26.65'te vanilla trident'ler için aynısını listeler (6939, açık): Bedrock istemcisi her zaman kendini
fırlatmaz. Twilight'ın görebildiği olayların sırasıdır: kendini fırlatan istemci, Java sunucusu yanıt vermeden önce
dönme saldırısı bayrağını (`START_SPIN_ATTACK`) ayarlar; Java sunucusunun kendi bayrağı ise varlık verisiyle gelir.
Bu yüzden köprü, trident ne olursa olsun, dönme saldırısı Java sunucusunun varlık verisiyle başladığında fırlatır:
bunu zaten başlatmış bir istemci tekrar itilmez, başlatmayan (özel eşya veya başarısız olan vanilla) fırlatma alır.
Bir çalışmanın ilk beş fırlatması "Riptide launch sent" olarak seviye, trident türü ve yüzme durumuyla günlüğe
yazılır.

Oyun içinde henüz doğrulanmadı: bunun suyu düzelttiği ve hiçbir istemcinin iki kez itilmediği. İki kez itilirse veya
su hâlâ çalışmazsa, günlük satırları köprünün ne gördüğünü söyler.

## Sınırlar

- Java, yerdeki oyuncuyu fırlatmadan önce 1,2 blok kaldırır; Twilight yalnızca fırlatmayı gönderir.
- Güç vanilla formülüdür; Riptide büyüsünü değiştiren bir datapack okunmaz.

### Denendi

Oyun içinde Geyser-Spigot ile, yağmurda Bedrock istemcisiyle: örste Riptide büyüsü uygulanmış özel bir trident
oyuncuyu vanilla Riptide trident'i gibi fırlatır ve atış yönüne döndürür. Proxy derlemesi aynı kodu paylaşır;
oyun içinde henüz denenmedi. Fırlatma sayıları birim testlerle (`RiptideLaunchTest`) sınanır.

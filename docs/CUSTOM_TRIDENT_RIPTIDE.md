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

Vanilla tridents, tridents without Riptide, thrown tridents, other players and every Geyser packet stay as they
were. A failure is logged once and leaves the player spinning as before. `/twilight diagnose` lists the layer as
"custom trident riptide". There is no setting and no pack rebuild.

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

### Sınırlar

- Java, yerdeki oyuncuyu fırlatmadan önce 1,2 blok kaldırır; Twilight yalnızca fırlatmayı gönderir.
- Güç vanilla formülüdür; Riptide büyüsünü değiştiren bir datapack okunmaz.

### Denendi

Oyun içinde Geyser-Spigot ile, yağmurda Bedrock istemcisiyle: örste Riptide büyüsü uygulanmış özel bir trident
oyuncuyu vanilla Riptide trident'i gibi fırlatır ve atış yönüne döndürür. Proxy derlemesi aynı kodu paylaşır;
oyun içinde henüz denenmedi. Fırlatma sayıları birim testlerle (`RiptideLaunchTest`) sınanır.

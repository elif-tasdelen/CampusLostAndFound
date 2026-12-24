# Server protokolü

Arayüzü yazanlar için: server'a hangi mesaj gider, ne cevap gelir ve `NetworkClient` nasıl kullanılır.
Bağlantı TCP'dir (varsayılan port 5555), mesajlar `NetworkMessage` nesnesi olarak gönderilir.

## Kurallar

- Giriş yapılmadan server hiçbir veri göndermez ve `LOGIN` dışındaki istekleri `ERROR` ile reddeder.
- 15 saniye içinde giriş yapmayan bağlantı kapatılır. Bu yüzden bağlantıyı **Login butonuna basılınca** açın, ekran açılırken değil.
- İlanı veren ve isteği gönderen kişiyi server, giriş yapan kullanıcıdan alır. Client'ın gönderdiği isim dikkate alınmaz.
- Yetkiyi server kontrol eder. Butonu gizlemek yalnızca görünüm içindir.
- Öğrenci, `item.getClaims()` içinde **yalnızca kendi isteklerini** görür. Admin hepsini görür.
- Öğrenciye ilanın yalnızca adı, türü, kategorisi, durumu ve tarihi gelir. Açıklama, konum, bildiren kişi ve saklama yeri gizlidir (`item.areDetailsHidden()`), böylece bunlara bakarak sahte istek yazılamaz. İlanı veren ve isteği onaylanan kişi ayrıntıları görür.

## Client'tan server'a

| Mesaj | Alanlar | Kim | Cevap |
|---|---|---|---|
| `LOGIN` | `studentId`, `password`, `adminLogin` | Giriş yapmamış client | `LOGIN_SUCCESS` veya `LOGIN_FAILED` |
| `SYNC_ALL` | - | Herkes | `ALL_ITEMS_RESPONSE` |
| `REPORT_ITEM` | `item` | Herkes | Herkese `ITEM_ADDED` |
| `SUBMIT_CLAIM` | `itemId`, `claim` | Herkes | Gönderene `CLAIM_ACCEPTED` veya `CLAIM_REFUSED`. Kabul edilirse adminlere ve gönderene `ITEM_UPDATED` |
| `APPROVE_CLAIM` | `itemId`, `claimId` | Yalnızca admin | Herkese `ITEM_UPDATED`, eşya `READY_FOR_PICKUP` olur ve onaylanan öğrenci eşya ID'sini görür |
| `COMPLETE_HANDOVER` | `itemId`, `claimId`, `pickupId` | Yalnızca admin | İstek hâlâ onaylıysa ve eşya ID'si doğruysa herkese `ITEM_UPDATED`, eşya `RETURNED` olur. Yanlışsa `ERROR` |
| `REJECT_CLAIM` | `itemId`, `claimId` | Yalnızca admin | Adminlere ve isteğin sahibine `ITEM_UPDATED`, eşyanın durumu değişmez |
| `SET_QUESTION` | `itemId`, `secretQuestion`, `secretAnswer` | Yalnızca admin | Herkese `ITEM_UPDATED`, cevap yalnızca adminlere gider |
| `UPDATE_STATUS` | `itemId`, `status` | Yalnızca admin | Herkese `ITEM_UPDATED`. Bulunan eşya bu yolla `RETURNED` yapılamaz, eşya ID'si gerekir |
| `DELETE_ITEM` | `itemId` | Admin her ilanı, öğrenci yalnızca kendi kayıp ilanını (`item.canBeDeletedBy(user)`) | Herkese `ITEM_DELETED`, ilan ve istekleri kalıcı olarak silinir |

`LOGIN` ve `SUBMIT_CLAIM` dışındaki bir istek kabul edilmezse yalnızca gönderene `ERROR` gelir, nedeni `message` alanındadır.

### Sahiplik isteği kuralları

Server isteği şu durumlarda kaydetmez ve `CLAIM_REFUSED` gönderir:
- Eşyanın durumu `FOUND` değilse.
- Eşyayı isteği gönderen kişi bildirmişse.
- Eşyanın gizli sorusu varsa ve cevap boşsa.
- Aynı kişinin bu eşya için bekleyen bir isteği varsa. Admin reddettikten sonra yeniden istek gönderilebilir.

### Gizli soru ve eşya ID'si

- Admin, bulunan eşyaya isteğe bağlı bir soru ve doğru cevabını ekler (`sendSecretQuestion`). Soru herkese, doğru cevap yalnızca adminlere gider. Bekleyen istek varken veya eşya `FOUND` değilken soru değişmez. İkisi boş gönderilirse soru silinir. Soru varsa cevapsız istek kabul edilmez.
- Her eşyanın 6 rakamlı, değişmeyen ve benzersiz bir ID'si vardır: `item.getPickupId()`. Server ilanı kaydederken rastgele üretir, client'ın gönderdiği değer dikkate alınmaz. Metin olarak saklanır, baştaki sıfırlar kaybolmaz. Eski dosyalardaki eşyalara server açılırken verilir.
- `item.getId()` ile karıştırmayın: o, programın içinde kullanılan anahtardır, herkese gider ve mesajlardaki `itemId` odur.
- `getPickupId()` yalnızca adminlerde ve isteği o an onaylı olan öğrencide doludur. Eşyayı bulan kişi dahil herkese `null` gelir. Bildirim metinlerinde de yer almaz.
- Öğrenci ID'yi teslimde söyler, admin `sendHandover` ile gönderir. Teslim yalnızca eşya `READY_FOR_PICKUP` iken ve gönderilen `claimId` o an onaylı istek ise yapılır.
- Öğrenci gelmezse admin durumu yeniden `FOUND` yapar: onay iptal olur. ID aynı kalır ama eski öğrenciye teslim yapılamaz. Başkası onaylanırsa admin, eşyayı alacak öğrencinin adını ve numarasını teslim ekranında görür.

`CLAIM_REFUSED` ile admin'in reddetmesi farklıdır: ilkinde istek hiç kaydedilmez, ikincisinde kayıtlı isteğin durumu `REJECTED` olur.

## Server'dan client'a

| Mesaj | Alanlar | Anlamı |
|---|---|---|
| `LOGIN_SUCCESS` | `user`, `role` | Giriş yapıldı, ardından liste gelir |
| `LOGIN_FAILED` | `message` | Giriş reddedildi, nedeni kullanıcıya gösterilebilir |
| `ALL_ITEMS_RESPONSE` | `items` | Tüm ilanlar |
| `ITEM_ADDED`, `ITEM_UPDATED` | `item`, `message` | Yeni veya değişen ilan ve bildirim metni |
| `ITEM_DELETED` | `itemId`, `message` | İlan silindi, listeden çıkarılmalı |
| `NOTIFICATION` | `message` | Bilgi mesajı. Olası eşleşme uyarıları yalnızca adminlere gider |
| `CLAIM_ACCEPTED` | `itemId` | Sahiplik isteği kaydedildi, admin onayı bekliyor |
| `CLAIM_REFUSED` | `itemId`, `message` | Sahiplik isteği kaydedilmedi, nedeni kullanıcıya gösterilebilir |
| `ERROR` | `message` | İstek yapılamadı |

`LOGIN_FAILED` nedenleri:
- `Student ID or password is incorrect.` (admin girişinde `User name or password is incorrect.`)
- `This account is not an admin account.` (öğrenci, admin girişi seçmiş)
- `Please use the admin login for this account.` (admin, admin girişini seçmemiş)

## NetworkClient kullanımı

```java
// Login butonuna basılınca, arka plan thread'inde (connect() bekletir):
NetworkClient client = new NetworkClient(host, port, studentId);
client.setOnLoginSuccess((user, role) -> {
    session.setCurrentUser(user);
    session.setNetworkClient(client);
    // role == UserRole.ADMIN ise admin paneli, değilse ana sayfa
});
client.setOnLoginFailed(reason -> {
    errorLabel.setText(reason);
    client.disconnect();
});
client.setOnAllItemsReceived(session::replaceAllItems);
client.setOnItemAdded(session::upsertItem);
client.setOnItemUpdated(session::upsertItem);
client.setOnItemDeleted(session::removeItem);
client.setOnNotification(session::addNotification);
client.setOnError(text -> session.addNotification("ERROR: " + text));

client.connect();                               // IOException: server kapalı
client.login(studentId, password, adminLogin);
```

- Callback'leri `connect()` çağrısından **önce** atayın. Hepsi JavaFX thread'inde çalışır.
- Başarısız girişten sonra `disconnect()` çağırın, yeni denemede yeni bir `NetworkClient` oluşturun.
- `sendOwnershipClaim` çağırmadan önce `setOnClaimAccepted` ve `setOnClaimRefused` atayın, başarı mesajını yalnızca `onClaimAccepted` içinde gösterin. Bağlantı cevap gelmeden koparsa da `onClaimRefused` çalışır, yani buton pasif kalmaz. Örnek: `ClaimController.onSubmitClaim()`.
- Rolü yalnızca `onLoginSuccess` verir, `User` içinde yoktur. Ekranlarda gerekiyorsa `AppSession` içinde saklayın.

| Metot | Ne yapar |
|---|---|
| `login(studentId, password, adminLogin)` | Giriş isteği |
| `requestSyncAll()` | Listeyi yeniden ister |
| `sendNewItem(item)` | İlan verir |
| `sendOwnershipClaim(itemId, claim)` | Sahiplik isteği gönderir |
| `sendApproveClaim(itemId, claimId)` | İsteği onaylar (admin) |
| `sendSecretQuestion(itemId, question, answer)` | Gizli soruyu ekler, değiştirir veya siler (admin) |
| `sendHandover(itemId, claimId, pickupId)` | Öğrencinin söylediği 6 rakamlı ID ile teslimi tamamlar (admin) |
| `sendRejectClaim(itemId, claimId)` | İsteği reddeder (admin) |
| `sendStatusUpdate(itemId, status)` | Durumu değiştirir (admin) |
| `sendDeleteItem(itemId)` | İlanı siler (admin veya kayıp ilanın sahibi) |
| `disconnect()` | Çıkış |

## Demo hesapları

Hesaplar ilk açılışta `data/users.dat` dosyasında oluşturulur. Bu dosya commit edilmez.

| Öğrenci no / kullanıcı adı | Şifre | Ad | Rol |
|---|---|---|---|
| 22010401 | 1234 | Ayşe Yılmaz | Öğrenci |
| 22010455 | 1234 | Mehmet Demir | Öğrenci |
| 22010512 | 1234 | Zeynep Kaya | Öğrenci |
| 22010623 | 1234 | Can Arslan | Öğrenci |
| 22010734 | 1234 | Selin Şahin | Öğrenci |
| admin | 1234 | Kampüs Güvenlik | Admin |

## Bilinen sınır

Bağlantı şifreli değildir (TLS yok). Şifreler server'da hash'li durur ama ağda açık gider. Demo hesapları dışında gerçek şifre kullanmayın.

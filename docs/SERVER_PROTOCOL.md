# Server protokolü

Arayüzü yazanlar için: server'a hangi mesaj gider, ne cevap gelir ve `NetworkClient` nasıl kullanılır.
Bağlantı TCP'dir (varsayılan port 5555), mesajlar `NetworkMessage` nesnesi olarak gönderilir.

## Kurallar

- Giriş yapılmadan server hiçbir veri göndermez ve `LOGIN` dışındaki istekleri `ERROR` ile reddeder.
- 15 saniye içinde giriş yapmayan bağlantı kapatılır. Bu yüzden bağlantıyı **Login butonuna basılınca** açın, ekran açılırken değil.
- İlanı veren ve isteği gönderen kişiyi server, giriş yapan kullanıcıdan alır. Client'ın gönderdiği isim dikkate alınmaz.
- Yetkiyi server kontrol eder. Butonu gizlemek yalnızca görünüm içindir.
- Öğrenci, `item.getClaims()` içinde **yalnızca kendi isteklerini** görür. Admin hepsini görür.

## Client'tan server'a

| Mesaj | Alanlar | Kim | Cevap |
|---|---|---|---|
| `LOGIN` | `studentId`, `password`, `adminLogin` | Giriş yapmamış client | `LOGIN_SUCCESS` veya `LOGIN_FAILED` |
| `SYNC_ALL` | - | Herkes | `ALL_ITEMS_RESPONSE` |
| `REPORT_ITEM` | `item` | Herkes | Herkese `ITEM_ADDED` |
| `SUBMIT_CLAIM` | `itemId`, `claim` | Herkes | Adminlere ve gönderene `ITEM_UPDATED` |
| `APPROVE_CLAIM` | `itemId`, `claimId` | Yalnızca admin | Herkese `ITEM_UPDATED`, eşya `RETURNED` olur |
| `REJECT_CLAIM` | `itemId`, `claimId` | Yalnızca admin | Adminlere ve isteğin sahibine `ITEM_UPDATED`, eşyanın durumu değişmez |
| `UPDATE_STATUS` | `itemId`, `status` | Yalnızca admin | Herkese `ITEM_UPDATED` |

İstek kabul edilmezse yalnızca gönderene `ERROR` gelir, nedeni `message` alanındadır.

## Server'dan client'a

| Mesaj | Alanlar | Anlamı |
|---|---|---|
| `LOGIN_SUCCESS` | `user`, `role` | Giriş yapıldı, ardından liste gelir |
| `LOGIN_FAILED` | `message` | Giriş reddedildi, nedeni kullanıcıya gösterilebilir |
| `ALL_ITEMS_RESPONSE` | `items` | Tüm ilanlar |
| `ITEM_ADDED`, `ITEM_UPDATED` | `item`, `message` | Yeni veya değişen ilan ve bildirim metni |
| `NOTIFICATION` | `message` | Bilgi mesajı, olası eşleşme gibi |
| `ERROR` | `message` | İstek yapılamadı |

`LOGIN_FAILED` nedenleri:
- `Student ID or password is incorrect.`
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
client.setOnNotification(session::addNotification);
client.setOnError(text -> session.addNotification("ERROR: " + text));

client.connect();                               // IOException: server kapalı
client.login(studentId, password, adminLogin);
```

- Callback'leri `connect()` çağrısından **önce** atayın. Hepsi JavaFX thread'inde çalışır.
- Başarısız girişten sonra `disconnect()` çağırın, yeni denemede yeni bir `NetworkClient` oluşturun.
- Rolü yalnızca `onLoginSuccess` verir, `User` içinde yoktur. Ekranlarda gerekiyorsa `AppSession` içinde saklayın.

| Metot | Ne yapar |
|---|---|
| `login(studentId, password, adminLogin)` | Giriş isteği |
| `requestSyncAll()` | Listeyi yeniden ister |
| `sendNewItem(item)` | İlan verir |
| `sendOwnershipClaim(itemId, claim)` | Sahiplik isteği gönderir |
| `sendApproveClaim(itemId, claimId)` | İsteği onaylar (admin) |
| `sendRejectClaim(itemId, claimId)` | İsteği reddeder (admin) |
| `sendStatusUpdate(itemId, status)` | Durumu değiştirir (admin) |
| `disconnect()` | Çıkış |

## Demo hesapları

Hesaplar ilk açılışta `data/users.dat` dosyasında oluşturulur. Bu dosya commit edilmez.

| Öğrenci no | Şifre | Ad | Rol |
|---|---|---|---|
| 22010401 | ayse123 | Ayşe Yılmaz | Öğrenci |
| 22010455 | mehmet123 | Mehmet Demir | Öğrenci |
| 22010512 | zeynep123 | Zeynep Kaya | Öğrenci |
| 22010623 | can123 | Can Arslan | Öğrenci |
| 22010734 | selin123 | Selin Şahin | Öğrenci |
| SEC-01 | admin123 | Kampüs Güvenlik | Admin |

## Bilinen sınır

Bağlantı şifreli değildir (TLS yok). Şifreler server'da hash'li durur ama ağda açık gider. Demo hesapları dışında gerçek şifre kullanmayın.

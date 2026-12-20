/**
 * Smart Finance → Google Sheets (Web App nhận giao dịch từ app Android, D105).
 * Dán vào Apps Script của Google Sheet (Tiện ích mở rộng → Apps Script). Hướng dẫn deploy: README.md cùng thư mục.
 *
 * App gửi:  { "token": "...", "transactions": [ { id, timestamp, time, bank, direction, amount,
 *             description, category, rawText }, ... ] }   (cũng nhận một object giao dịch đơn lẻ)
 * Trả về:   { "status": "ok" | "duplicate" | "error", "inserted": n, "duplicates": m, "message"?: "..." }
 *           "ok"/"duplicate" ⇒ app đánh dấu SYNCED và không gửi lại.
 */

var HEADERS = ['id_giao_dich', 'Thoi_gian', 'Ngan_hang', 'Loai_giao_dich', 'So_tien', 'Noi_dung_CK', 'Danh_muc', 'Tin_nhan_goc'];
var TIME_ZONE = 'Asia/Ho_Chi_Minh';
var LOCK_WAIT_MS = 30000;

function doPost(e) {
  try {
    var body = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    if (!isAuthorized_(body.token)) return reply_({ status: 'error', message: 'unauthorized' });
    var list = Array.isArray(body.transactions) ? body.transactions : (body.id ? [body] : []);
    if (list.length === 0) return reply_({ status: 'error', message: 'empty' });

    // KHOÁ ĐỒNG BỘ: 2 giao dịch tới cùng lúc sẽ xếp hàng ở đây. Không có khoá, cả 2 request cùng đọc
    // cột A (chưa thấy id của nhau) rồi cùng ghi vào một dòng trống ⇒ ghi đè hoặc chèn trùng.
    var lock = LockService.getScriptLock();
    if (!lock.tryLock(LOCK_WAIT_MS)) return reply_({ status: 'error', message: 'busy' }); // app sẽ thử lại sau
    try {
      return reply_(appendAll_(list));
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return reply_({ status: 'error', message: String(err) });
  }
}

/** Mở URL Web App trên trình duyệt để kiểm tra đã deploy đúng. */
function doGet() {
  return reply_({ status: 'ok', app: 'smartfinance-sheets' });
}

function appendAll_(list) {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var byYear = {};
  list.forEach(function (tx) {
    if (!tx || !tx.id) return; // dòng hỏng: bỏ qua, không chặn cả lô
    var year = yearOf_(tx);
    (byYear[year] = byYear[year] || []).push(tx);
  });

  var inserted = 0;
  var duplicates = 0;
  Object.keys(byYear).forEach(function (year) {
    var sheet = getOrCreateYearSheet_(ss, year);
    var ids = existingIds_(sheet);
    var rows = [];
    byYear[year].forEach(function (tx) {
      var id = String(tx.id);
      // CHỐNG TRÙNG Ở SERVER: id đã có ở cột A (app gửi lại vì mất phản hồi, timeout…) ⇒ không ghi lần 2.
      if (ids[id]) { duplicates++; return; }
      ids[id] = true; // chặn cả trường hợp cùng id lặp lại trong một lô
      rows.push(toRow_(tx));
    });
    if (rows.length > 0) {
      sheet.getRange(sheet.getLastRow() + 1, 1, rows.length, HEADERS.length).setValues(rows);
      inserted += rows.length;
    }
  });
  return { status: inserted > 0 ? 'ok' : 'duplicate', inserted: inserted, duplicates: duplicates };
}

/** Tab theo năm của giao dịch (vd "2026"); tab mới ⇒ ghi dòng tiêu đề, cố định hàng 1, cột A dạng văn bản. */
function getOrCreateYearSheet_(ss, year) {
  var sheet = ss.getSheetByName(year);
  if (sheet) return sheet;
  sheet = ss.insertSheet(year);
  sheet.getRange(1, 1, 1, HEADERS.length).setValues([HEADERS]).setFontWeight('bold');
  sheet.setFrozenRows(1);
  sheet.getRange('A:A').setNumberFormat('@');
  sheet.getRange('E:E').setNumberFormat('#,##0');
  return sheet;
}

/** Đọc toàn bộ cột A một lần (nhanh hơn tìm từng id) ⇒ bảng tra id đã có. */
function existingIds_(sheet) {
  var ids = {};
  var last = sheet.getLastRow();
  if (last < 2) return ids;
  sheet.getRange(2, 1, last - 1, 1).getValues().forEach(function (r) {
    if (r[0] !== '') ids[String(r[0])] = true;
  });
  return ids;
}

function toRow_(tx) {
  return [
    String(tx.id),
    text_(tx.time || Utilities.formatDate(new Date(Number(tx.timestamp) || Date.now()), TIME_ZONE, 'yyyy-MM-dd HH:mm:ss')),
    text_(tx.bank),
    tx.direction === 'Thu' ? 'Thu' : 'Chi',
    Math.abs(Number(tx.amount) || 0),
    text_(tx.description),
    text_(tx.category),
    text_(tx.rawText),
  ];
}

/** Văn bản bắt đầu bằng = + - @ bị Sheets hiểu là công thức ⇒ thêm ' để luôn là chữ (chống chèn công thức). */
function text_(value) {
  var s = value == null ? '' : String(value);
  return /^[=+\-@]/.test(s) ? "'" + s : s;
}

function yearOf_(tx) {
  var m = /^(\d{4})-/.exec(String(tx.time || ''));
  if (m) return m[1];
  return Utilities.formatDate(new Date(Number(tx.timestamp) || Date.now()), TIME_ZONE, 'yyyy');
}

/** Có đặt Script Property SF_TOKEN ⇒ bắt buộc app gửi đúng mã; chưa đặt ⇒ ai có URL cũng ghi được. */
function isAuthorized_(token) {
  var expected = PropertiesService.getScriptProperties().getProperty('SF_TOKEN');
  return !expected || token === expected;
}

function reply_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

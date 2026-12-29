/* 오래된 폰에서도 읽히는 옛 문법으로만 쓴다: 화면이 안 켜지면 까닭을 알려 준다 */
setTimeout(function () {
  if (window.WL) return;
  document.getElementById('view').innerHTML = '<div style="padding:80px 24px;text-align:center"><b style="font-size:20px">업데이트가 하나 필요해요</b><br><br>Play 스토어에서 <b>Android System WebView</b>와 <b>Chrome</b>을 업데이트한 뒤 다시 열어 주세요</div>';
}, 1500);

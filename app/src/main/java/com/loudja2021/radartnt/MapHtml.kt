package com.loudja2021.radartnt

object MapHtml {

    val HTML = """
    <!DOCTYPE html>
    <html>
    <head>
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
    <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
    <style>
      html,body,#map{height:100%;margin:0;background:#000}
      .lbl{color:#fff;font-weight:bold;font-size:11px;text-shadow:1px 1px 2px #000;white-space:nowrap}
      .lblBig{color:#ffff00;font-weight:bold;font-size:15px;text-shadow:1px 1px 2px #000;white-space:nowrap}
      #panel{position:absolute;top:8px;right:8px;z-index:1000;background:rgba(0,0,0,0.65);
        color:#fff;font-size:12px;padding:6px 10px;border-radius:8px;direction:rtl;
        font-family:sans-serif;line-height:1.7}
    </style>
    </head>
    <body>
    <div id="map"></div>
    <div id="panel">جارٍ البحث عن إشارة...</div>
    <script>
      var map = L.map('map').setView([35, 8], 3);
      L.control.scale({imperial:false}).addTo(map);

      // خريطة قمر صناعي دائما
      var satBase = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}');
      var labels = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}');
      satBase.addTo(map);
      labels.addTo(map);

      function toggleBase() {
        // تبقى خريطة قمر صناعي دائما
      }

      var layer = L.layerGroup().addTo(map);
      var centered = false;
      var linesOn = true;
      var selected = '';
      var trails = {};
      var lastArr = [], lastLa = 0, lastLo = 0;

      function toggleLines() { linesOn = !linesOn; draw(); }
      function highlight(label) { selected = label; draw(); }
      function clearTrails() { trails = {}; draw(); }
      function centerMe() { if (lastLa !== 0 || lastLo !== 0) map.setView([lastLa, lastLo], 5); }

      function dot(color, label) {
        var big = (label === selected);
        var size = big ? 16 : 8;
        var cls = big ? 'lblBig' : 'lbl';
        return L.divIcon({
          className: '',
          iconSize: [70, 20],
          iconAnchor: [5, 5],
          html: '<span style="display:inline-block;width:' + size + 'px;height:' + size +
                'px;border-radius:50%;background:' + color +
                ';border:1px solid #fff"></span> <span class="' + cls + '">' + label + '</span>'
        });
      }

      // لوحة المعلومات: تعد غير المستقبلة فعلا
      function updatePanel() {
        var c = {G:0, E:0, R:0, C:0, I:0, J:0, S:0, '?':0};
        for (var k = 0; k < lastArr.length; k++) {
          var ch = lastArr[k][3].charAt(0);
          if (c.hasOwnProperty(ch)) c[ch]++; else c['?']++;
        }
        document.getElementById('panel').innerHTML =
          'المستقبلة: ' + lastArr.length + '<br>' +
          '🔴 ' + c.G + '  🟠 ' + c.E + '  🟢 ' + c.R + '  🔵 ' + c.C + '<br>' +
          '🟡 ' + c.I + '  🟣 ' + c.J + '  🟤 ' + c.S + '  ⚪ ' + c['?'];
      }

      function draw() {
        layer.clearLayers();
        updatePanel();

        // خط القبلة نحو الكعبة
        L.polyline([[lastLa, lastLo], [21.4225, 39.8262]],
          {color: '#ffd700', weight: 2, opacity: 0.8, dashArray: '6,6'}).addTo(layer);
        L.marker([21.4225, 39.8262], {icon: dot('#ffd700', 'الكعبة')}).addTo(layer);

        // موقعي كيما Google Maps
        L.circle([lastLa, lastLo], {radius: 50000, color: '#4285f4', weight: 1,
          fillColor: '#4285f4', fillOpacity: 0.15}).addTo(layer);
        L.marker([lastLa, lastLo], {icon: L.divIcon({
          className: '',
          iconSize: [70, 20],
          iconAnchor: [9, 9],
          html: '<span style="display:inline-block;width:16px;height:16px;border-radius:50%;' +
                'background:#4285f4;border:3px solid #fff;box-shadow:0 0 4px #000"></span> ' +
                '<span class="lbl">أنا</span>'
        })}).addTo(layer);

        for (var k = 0; k < lastArr.length; k++) {
          var a = lastArr[k];
          if (trails[a[3]] && trails[a[3]].length > 1) {
            L.polyline(trails[a[3]], {color: a[2], weight: 2, opacity: 0.8}).addTo(layer);
          }
          L.marker([a[0], a[1]], {icon: dot(a[2], a[3])}).addTo(layer);
          if (linesOn) {
            L.polyline([[lastLa, lastLo], [a[0], a[1]]],
              {color: a[2], weight: 1, opacity: 0.5}).addTo(layer);
          }
        }
      }

      function setSats(arr, la, lo) {
        // اللي ضاعت إشارتهم يتمسح أثرهم
        var present = {};
        for (var k = 0; k < arr.length; k++) present[arr[k][3]] = true;
        for (var key in trails) {
          if (!present[key]) delete trails[key];
        }
        for (var k = 0; k < arr.length; k++) {
          var a = arr[k];
          if (!trails[a[3]]) trails[a[3]] = [];
          trails[a[3]].push([a[0], a[1]]);
          if (trails[a[3]].length > 60) trails[a[3]].shift();
        }
        lastArr = arr;
        lastLa = la;
        lastLo = lo;
        draw();
        if (!centered) {
          map.setView([la, lo], 3);
          centered = true;
        }
      }
    </script>
    </body>
    </html>
    """.trimIndent()
}

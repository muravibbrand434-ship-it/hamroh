const C="hamroh-v1";const FILES=["./","index.html","manifest.webmanifest","icon-192.png","fonts/jakarta_regular.ttf","fonts/jakarta_medium.ttf","fonts/jakarta_semibold.ttf","fonts/jakarta_bold.ttf"];
self.addEventListener("install",e=>{e.waitUntil(caches.open(C).then(c=>c.addAll(FILES)).then(()=>self.skipWaiting()))});
self.addEventListener("activate",e=>{e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(x=>x!==C).map(x=>caches.delete(x)))).then(()=>self.clients.claim()))});
// Avval tarmoq (yangi versiya), bo'lmasa kesh (internetsiz ochilishi uchun). Faqat o'z fayllarimiz.
self.addEventListener("fetch",e=>{const u=new URL(e.request.url);if(e.request.method!=="GET"||u.origin!==location.origin)return;
e.respondWith(fetch(e.request).then(r=>{const cp=r.clone();caches.open(C).then(c=>c.put(e.request,cp));return r}).catch(()=>caches.match(e.request).then(r=>r||caches.match("index.html"))))});

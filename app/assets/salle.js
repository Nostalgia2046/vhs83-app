/* VHS83, l'appli : ajouté à la page du salon CyTube, seulement dans l'appli. */
(function () {
  if (window.vapp) return;

  var css = document.createElement('style');
  css.textContent = `
/* chat seul */
html.vapp-chat #btfw-leftpad,
html.vapp-chat .vhs83-cine { display: none !important; }
html.vapp-chat body #btfw-grid { grid-template-rows: minmax(0, 1fr) !important; grid-template-columns: minmax(0, 1fr) !important; }
html.vapp-chat body #btfw-grid #btfw-chatcol { grid-area: 1 / 1 !important; height: 100% !important; min-height: 0 !important; }

/* téléphone couché : le film partout, le chat flotte dessus */
html:not(.vapp-chat) body.btfw-phone-landscape #btfw-grid.btfw-grid--vertical { grid-template-columns: minmax(0, 1fr) 0 !important; column-gap: 0 !important; }
html:not(.vapp-chat) body.btfw-phone-landscape:not(.vhs83-cinema) #btfw-chatcol {
  position: fixed !important; z-index: 1250 !important; inset: auto auto 0 0 !important;
  width: 56% !important; height: 62% !important; min-height: 0 !important;
  margin: 0 !important; padding: 0 0 14px 14px !important; border: 0 !important; box-shadow: none !important;
  background: linear-gradient(60deg, rgba(0, 0, 0, .85) 20%, transparent 72%) !important;
  pointer-events: none !important;
}
html:not(.vapp-chat) body.btfw-phone-landscape #chatwrap { background: none !important; border: 0 !important; box-shadow: none !important; backdrop-filter: none !important; }
html:not(.vapp-chat) body.btfw-phone-landscape :is(.btfw-chat-topbar, .btfw-chat-bottombar) { display: none !important; }
html:not(.vapp-chat) body.btfw-phone-landscape #messagebuffer {
  background: none !important; overflow: hidden !important; max-width: 380px;
  text-shadow: 0 1px 4px #000; font-weight: 600; --btfw-emote-size: 56px !important;
  -webkit-mask: linear-gradient(transparent, #000 30%);
}
.vapp-sortir { display: none; }
body.btfw-phone-landscape .vapp-sortir { display: block; position: fixed; left: 12px; top: 12px; z-index: 1300; width: 44px; height: 40px; padding: 0; border: 1px solid rgba(255, 255, 255, .35); border-radius: 20px; background: rgba(0, 0, 0, .6); color: #fff; font: 700 22px/1 Roboto, sans-serif; }
body.btfw-phone-landscape .vhs83-cine { left: 66px !important; }
body.btfw-phone-landscape .vhs83-cine::before { content: "Cacher le chat" !important; }
body.vhs83-cinema.btfw-phone-landscape .vhs83-cine::before { content: "Afficher le chat" !important; }

/* effet cassette */
:is(html.vapp-louee, html.vapp-usee) #videowrap::before,
:is(html.vapp-louee, html.vapp-usee) #videowrap::after { content: ""; position: absolute; left: 0; right: 0; top: 0; z-index: 1100; pointer-events: none; }
:is(html.vapp-louee, html.vapp-usee) #videowrap::before { bottom: 0; background: repeating-linear-gradient(rgba(0, 0, 0, .26) 0 1px, transparent 1px 3px); }
:is(html.vapp-louee, html.vapp-usee) #videowrap::after { height: 16%; background: linear-gradient(transparent, rgba(255, 255, 255, .16) 45%, rgba(53, 224, 255, .12) 55%, transparent); animation: vappBande 6s linear infinite; }
html.vapp-usee #videowrap::before { background: repeating-linear-gradient(rgba(0, 0, 0, .46) 0 1px, transparent 1px 3px), repeating-linear-gradient(90deg, rgba(255, 45, 61, .08) 0 2px, rgba(53, 224, 255, .08) 2px 4px); }
html.vapp-usee #videowrap::after { height: 26%; animation-duration: 2.6s; }
@keyframes vappBande { from { transform: translateY(-100%); } to { transform: translateY(720%); } }
`;
  (document.head || document.documentElement).appendChild(css);

  var html = document.documentElement;
  var v = window.vapp = {
    seul: false, dort: false, coupe: false,

    regler: function (mode, cassette, dort) {
      v.seul = mode === 'chat';
      v.dort = dort;
      html.classList.toggle('vapp-chat', v.seul);
      html.classList.toggle('vapp-louee', cassette === 'louee');
      html.classList.toggle('vapp-usee', cassette === 'usee');
      v.film();
      v.enBas();
    },

    veille: function (oui) { v.dort = oui; v.film(); },

    /* arrête vraiment la vidéo (chat seul ou appli cachée), ou la redemande à CyTube */
    film: function () {
      if (v.seul || v.dort) {
        document.querySelectorAll('#videowrap iframe').forEach(function (f) {
          if (f.src !== 'about:blank') { f.src = 'about:blank'; v.coupe = true; }
        });
        document.querySelectorAll('#videowrap video, #videowrap audio').forEach(function (m) {
          if (!m.currentSrc && !m.getAttribute('src')) return;
          m.pause(); m.removeAttribute('src');
          m.querySelectorAll('source').forEach(function (s) { s.remove(); });
          m.load(); v.coupe = true;
        });
      } else if (v.coupe) {
        var b = document.getElementById('mediarefresh');
        if (b) { v.coupe = false; b.click(); }
      }
    },

    enBas: function () {
      [200, 700].forEach(function (t) {
        setTimeout(function () {
          var m = document.getElementById('messagebuffer');
          if (m) m.scrollTop = m.scrollHeight;
        }, t);
      });
    }
  };

  /* bouton pour cacher le chat, si la chaîne ne l'a pas déjà */
  function bouton() {
    if (document.querySelector('.vhs83-cine') || !document.body) return;
    var b = document.createElement('button');
    b.className = 'vhs83-cine';
    b.onclick = function () { document.body.classList.toggle('vhs83-cinema'); v.enBas(); };
    document.body.appendChild(b);
  }

  /* bouton pour quitter le plein écran */
  function sortie() {
    if (document.querySelector('.vapp-sortir') || !document.body) return;
    var b = document.createElement('button');
    b.className = 'vapp-sortir';
    b.textContent = '\u2039';
    b.setAttribute('aria-label', 'Quitter le plein écran');
    b.onclick = function () { location.href = 'vhs83:debout'; };
    document.body.appendChild(b);
  }
  sortie();

  var prevu = false;
  new MutationObserver(function () {
    if (prevu) return;
    prevu = true;
    setTimeout(function () {
      prevu = false;
      if (v.seul || v.dort) v.film();
      /* première visite : CyTube demande l'autorisation, on l'explique et on propose de la retenir */
      var a = document.getElementById('chanjs-allow'), c = document.getElementById('chanjs-save-pref');
      if (a && c && !c.dataset.vapp) {
        c.dataset.vapp = '1';
        c.checked = true;
        var p = document.createElement('p');
        p.textContent = 'Première visite ? Appuie sur Allow pour ouvrir la salle VHS83.';
        p.style.cssText = 'font-size:18px;font-weight:700;margin:8px 0';
        a.parentNode.insertBefore(p, a);
      }
    }, 120);
  }).observe(html, { childList: true, subtree: true });

  setTimeout(bouton, 9000);
})();

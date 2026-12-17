let presets=[{name:'HD',w:1280,h:720,desc:'Padrão compacto'},{name:'HD+',w:1366,h:768,desc:'Baixa resolução ampla'},{name:'Compact',w:960,h:600,desc:'Perfil compacto 16:10'},{name:'Balanced',w:1024,h:576,desc:'Proporção 16:9'},{name:'Wide',w:1152,h:648,desc:'Formato amplo'},{name:'Wide HD',w:1440,h:810,desc:'HD amplo'}];
let selected={name:'HD',w:1280,h:720,dpi:0};
const $=id=>document.getElementById(id);

/** Exibe um toast temporário na parte inferior da tela. */
function toast(message){
    const el=$('toast');
    if(!el) return;
    el.textContent=message;
    el.classList.add('show');
    clearTimeout(window.toastTimer);
    window.toastTimer=setTimeout(()=>el.classList.remove('show'),3200);
}

/** Navega para uma página pelo nome (home, devices, resolutions, studio, settings, extras). */
function showPage(name){
    document.querySelectorAll('.page').forEach(p=>p.classList.remove('active'));
    const target=$('page-'+name);
    if(target) target.classList.add('active');
    document.querySelectorAll('.nav-item').forEach(b=>{
        const isActive = b.dataset.page===name;
        b.classList.toggle('active',isActive);
        // Accessibility: aria-current
        b.setAttribute('aria-current', isActive ? 'page' : 'false');
    });
    if(name==='devices') renderDevices();
    if(name==='resolutions') renderPresets();
}

/** Seleciona um preset e atualiza o painel principal. */
function choose(w,h,name){
    selected={name,w,h,dpi:0};
    const resEl=$('selectedResolution');
    if(resEl) resEl.innerHTML=`${w}<span>×</span>${h}`;
    const profEl=$('selectedProfile');
    if(profEl) profEl.textContent=`${name.toUpperCase()} · LOW RESOLUTION`;
    document.querySelectorAll('.quick-btn').forEach((b,i)=>b.classList.toggle('active',i===presets.findIndex(p=>p.w===w&&p.h===h)));
    toast(`${name}: ${w} × ${h} selecionado`);
}

function selectPreset(i){const p=presets[i];choose(p.w,p.h,p.name)}

/** Renderiza os 4 presets rápidos na home. */
function renderQuick(){
    $('quickPresets').innerHTML=presets.slice(0,4).map((p,i)=>
        `<button class="preset-card" onclick="selectPreset(${i})" role="listitem"><strong>${p.name}</strong><span>${p.w} × ${p.h}</span></button>`
    ).join('');
}

/** Renderiza todos os presets com filtro opcional. */
function renderPresets(filter='all'){
    const list=presets.filter(p=>filter==='all'||filter==='low'||(filter==='wide'&&Math.abs((p.w/p.h)-(16/9))<0.025));
    $('allPresets').innerHTML=list.map((p,i)=>
        `<div class="resolution-item" role="listitem">
            <div class="device-icon" aria-hidden="true">▦</div>
            <div class="resolution-info">
                <b>${p.name}</b>
                <span>${p.desc}</span>
                <div class="resolution-value-small">${p.w} × ${p.h}</div>
            </div>
            <button onclick="choose(${p.w},${p.h},'${p.name}')" aria-label="Selecionar ${p.name} ${p.w}×${p.h}">SELECIONAR</button>
        </div>`
    ).join('')||'<p class="muted">Nenhum dispositivo encontrado.</p>';
}

function filterPresets(filter,button){
    document.querySelectorAll('.filter').forEach(b=>{
        b.classList.remove('active');
        b.setAttribute('aria-selected','false');
    });
    button.classList.add('active');
    button.setAttribute('aria-selected','true');
    renderPresets(filter);
}

// ─── Dispositivos ──────────────────────────────────────

function getDevices(){try{return JSON.parse(BaiSheng.getDevicesJson())}catch(e){return []}}

/** Carrega os presets do catálogo nativo (LowResolutionCatalog), com fallback local. */
function loadNativePresets(){
    try{
        const list=JSON.parse(BaiSheng.getLowPresetsJson());
        if(Array.isArray(list)&&list.length){
            presets=list.map(p=>({name:p.name,w:p.width,h:p.height,desc:'Perfil do catálogo'}));
        }
    }catch(e){/* mantém lista local */}
}

function renderDevices(){
    const q=($('deviceSearch')?.value||'').toLowerCase();
    const items=getDevices().filter(d=>(d.brand+' '+d.model).toLowerCase().includes(q));
    $('deviceList').innerHTML=items.map(d=>
        `<div class="device-card" role="listitem">
            <div class="device-icon" aria-hidden="true">▯</div>
            <div class="device-info">
                <b>${d.model}</b>
                <span>${d.brand} · ${d.width} × ${d.height}${d.referenceOnly?' · somente referência':''}</span>
            </div>
            <button ${d.referenceOnly?'disabled':''} onclick="useDevice(${d.width},${d.height},'${d.model.replace(/'/g,"\\'")}')">${d.referenceOnly?'REFERÊNCIA':'USAR'}</button>
        </div>`
    ).join('')||'<p class="muted">Nenhum dispositivo encontrado.</p>';
}

function useDevice(w,h,name){
    $('widthInput').value=w;
    $('heightInput').value=h;
    updatePreview();
    showPage('studio');
    toast(`Referência ${name} carregada no Studio`);
}

// ─── Resolution Studio ─────────────────────────────────

/** Calcula a razão simplificada de w:h. */
function ratio(w,h){
    if(!w||!h) return '—';
    let a=w,b=h;
    while(b){[a,b]=[b,a%b]}
    return `${w/a}:${h/a}`;
}

function updatePreview(){
    const w=+$('widthInput').value||0;
    const h=+$('heightInput').value||0;
    const ratioEl=$('ratioValue');
    const textEl=$('previewText');
    const screenEl=$('previewScreen');
    if(ratioEl) ratioEl.textContent=ratio(w,h);
    if(textEl) textEl.textContent=`${w||0} × ${h||0}`;
    if(screenEl) screenEl.style.aspectRatio=`${w||16}/${h||9}`;
}

/** Retorna o modo de ajuste selecionado (fit ou exact). */
function selectedFit(){
    return document.querySelector('input[name="fitMode"]:checked')?.value!=='exact';
}

// ─── Chamadas nativas (Kotlin ↔ JS Bridge) ─────────────

function applyNative(w,h,dpi,fit){
    try{
        BaiSheng.applyResolution(w,h,dpi,fit);
        toast('Aplicando resolução…');
    }catch(e){
        toast('Falha ao chamar o serviço Android.');
    }
}

/** Recebe resultados assíncronos das operações nativas. */
window.onNativeResult=function(message){ toast(message); };

function applySelected(){applyNative(selected.w,selected.h,selected.dpi,true)}

function applyStudio(){
    const w=+$('widthInput').value;
    const h=+$('heightInput').value;
    const dpi=+$('dpiInput').value||0;
    if(!Number.isInteger(w)||!Number.isInteger(h)||w<320||h<320){
        toast('Informe largura e altura válidas (mínimo 320).');
        return;
    }
    applyNative(w,h,dpi,selectedFit());
}

function restoreOriginal(){
    try{
        BaiSheng.restoreOriginal();
        toast('Restaurando configuração original…');
    }catch(e){toast('Não foi possível restaurar. Verifique o Shizuku.')}
}

function captureOriginal(){
    try{
        BaiSheng.captureOriginal();
        toast('Capturando configuração original…');
    }catch(e){toast('Falha ao salvar configuração original.')}
}

function saveBubbleProfile(isLow){
    const w=+$('widthInput').value;
    const h=+$('heightInput').value;
    const dpi=+$('dpiInput').value||0;
    if(!Number.isInteger(w)||!Number.isInteger(h)||w<320||h<320){
        toast('Informe largura e altura válidas.');
        return;
    }
    try{
        BaiSheng.saveBubbleProfile(isLow,w,h,dpi);
        toast('Salvando perfil…');
    }catch(e){toast('Não foi possível salvar o perfil.')}
}

function requestShizuku(){
    try{BaiSheng.requestShizuku();toast('Solicitação enviada ao Shizuku.')}catch(e){toast('Não foi possível solicitar autorização.')}
}

function toggleBubble(enabled){
    try{
        const message=enabled?BaiSheng.startBubble():BaiSheng.stopBubble();
        toast(message);
        const actual=!!BaiSheng.isBubbleEnabled();
        const t1=$('bubbleToggle');
        const t2=$('bubbleToggleSettings');
        if(t1) t1.checked=actual;
        if(t2) t2.checked=actual;
    }catch(e){
        const t1=$('bubbleToggle');
        const t2=$('bubbleToggleSettings');
        if(t1) t1.checked=false;
        if(t2) t2.checked=false;
        toast('Não foi possível alterar a bolha.');
    }
}

function openOverlaySettings(){
    try{BaiSheng.openOverlaySettings()}catch(e){toast('Configuração indisponível.')}
}

/** Atualiza o estado nativo na UI (conexão Shizuku, bolha, etc.). */
function refreshNativeState(){
    try{
        const connected=BaiSheng.getStatus();
        const statusEl=$('shizukuStatus');
        if(statusEl) statusEl.textContent=connected;
        const enabled=BaiSheng.isBubbleEnabled();
        const t1=$('bubbleToggle');
        const t2=$('bubbleToggleSettings');
        if(t1) t1.checked=enabled;
        if(t2) t2.checked=enabled;
    }catch(e){/* ignore durante inicialização */}
}

window.onNativeStatus=function(message){
    const statusEl=$('shizukuStatus');
    if(statusEl) statusEl.textContent=message;
    toast(message);
};

// ─── Sensibilidade / BSSE ──────────────────────────────

function updateSensitivity() {
    const sx = $('sensX');
    const sy = $('sensY');
    const sxv = $('sensXVal');
    const syv = $('sensYVal');

    if (!sx || !sy) return;

    if (sxv) sxv.textContent = parseFloat(sx.value).toFixed(1);
    if (syv) syv.textContent = parseFloat(sy.value).toFixed(1);

    // Atualiza aria-valuenow nos sliders
    if (sx) sx.setAttribute('aria-valuenow', parseFloat(sx.value).toFixed(1));
    if (sy) sy.setAttribute('aria-valuenow', parseFloat(sy.value).toFixed(1));

    try {
        if (window.BaiSheng && BaiSheng.setSensitivity) {
            BaiSheng.setSensitivity(parseFloat(sx.value), parseFloat(sy.value));
        }
    } catch (e) {
        console.error('Falha ao atualizar sensibilidade:', e);
    }
}

function toggleSensitivityOverlay(enabled) {
    const toggle = $('overlayToggle');
    const status = $('overlaySensStatus');

    if (!window.BaiSheng) {
        if (status) status.textContent = 'Ponte Android indisponível.';
        if (toggle) toggle.checked = false;
        return;
    }

    try {
        if (enabled) {
            updateSensitivity();
            const result = BaiSheng.enableSensitivityOverlay();
            if (!result || result.toLowerCase().startsWith('erro')) {
                if (toggle) toggle.checked = false;
            }
            if (status) status.textContent = result;
        } else {
            const result = BaiSheng.disableSensitivityOverlay();
            if (status) status.textContent = result;
        }
    } catch (e) {
        if (toggle) toggle.checked = false;
        if (status) status.textContent = 'Falha ao controlar o overlay.';
        console.error(e);
    }
}

// ─── Inicialização ─────────────────────────────────────

document.addEventListener('DOMContentLoaded', function(){
    loadNativePresets();
    renderQuick();
    renderPresets();
    renderDevices();
    refreshNativeState();

    // Sensibilidade
    const sensX = $('sensX');
    const sensY = $('sensY');
    if (sensX) sensX.addEventListener('input', updateSensitivity);
    if (sensY) sensY.addEventListener('input', updateSensitivity);
    updateSensitivity();

    // Preview do Studio
    ['widthInput','heightInput'].forEach(id=>{
        const el=$(id);
        if(el) el.addEventListener('input',updatePreview);
    });

    // Radio buttons do modo FIT/EXACT
    document.querySelectorAll('.mode-option input').forEach(r=>{
        r.addEventListener('change',()=>{
            document.querySelectorAll('.mode-option').forEach(el=>{
                el.classList.toggle('selected',el.querySelector('input').checked);
            });
        });
    });

    updatePreview();
});

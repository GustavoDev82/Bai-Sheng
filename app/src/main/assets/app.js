const presets=[{name:'HD',w:1280,h:720,desc:'Padrão compacto'},{name:'HD+',w:1366,h:768,desc:'Baixa resolução ampla'},{name:'Compact',w:960,h:600,desc:'Perfil compacto 16:10'},{name:'Balanced',w:1024,h:576,desc:'Proporção 16:9'},{name:'Wide',w:1152,h:648,desc:'Formato amplo'},{name:'Wide HD',w:1440,h:810,desc:'HD amplo'}];
let selected={name:'HD',w:1280,h:720,dpi:0};
const $=id=>document.getElementById(id);
function toast(message){const el=$('toast');el.textContent=message;el.classList.add('show');clearTimeout(window.toastTimer);window.toastTimer=setTimeout(()=>el.classList.remove('show'),3200)}
function showPage(name){document.querySelectorAll('.page').forEach(p=>p.classList.remove('active'));const target=$('page-'+name);if(target)target.classList.add('active');document.querySelectorAll('.nav-item').forEach(b=>b.classList.toggle('active',b.dataset.page===name));if(name==='devices')renderDevices();if(name==='resolutions')renderPresets()}
function choose(w,h,name){selected={name,w,h,dpi:0};$('selectedResolution').innerHTML=`${w}<span>×</span>${h}`;$('selectedProfile').textContent=`${name.toUpperCase()} · LOW RESOLUTION`;document.querySelectorAll('.quick-btn').forEach((b,i)=>b.classList.toggle('active',i===presets.findIndex(p=>p.w===w&&p.h===h)));toast(`${name}: ${w} × ${h} selecionado`)}
function selectPreset(i){const p=presets[i];choose(p.w,p.h,p.name)}
function renderQuick(){ $('quickPresets').innerHTML=presets.slice(0,4).map((p,i)=>`<button class="preset-card" onclick="selectPreset(${i})"><strong>${p.name}</strong><span>${p.w} × ${p.h}</span></button>`).join('') }
function renderPresets(filter='all'){ const list=presets.filter(p=>filter==='all'||filter==='low'||(filter==='wide'&&Math.abs((p.w/p.h)-(16/9))<0.025)); $('allPresets').innerHTML=list.map((p,i)=>`<div class="resolution-item"><div class="device-icon">▦</div><div class="resolution-info"><b>${p.name}</b><span>${p.desc}</span><div class="resolution-value-small">${p.w} × ${p.h}</div></div><button onclick="choose(${p.w},${p.h},'${p.name}')">SELECIONAR</button></div>`).join('') }
function filterPresets(filter,button){document.querySelectorAll('.filter').forEach(b=>b.classList.remove('active'));button.classList.add('active');renderPresets(filter)}
function getDevices(){try{return JSON.parse(BaiSheng.getDevicesJson())}catch(e){return []}}
function renderDevices(){const q=($('deviceSearch')?.value||'').toLowerCase();const items=getDevices().filter(d=>(d.brand+' '+d.model).toLowerCase().includes(q));$('deviceList').innerHTML=items.map(d=>`<div class="device-card"><div class="device-icon">▯</div><div class="device-info"><b>${d.model}</b><span>${d.brand} · ${d.width} × ${d.height}${d.referenceOnly?' · somente referência':''}</span></div><button ${d.referenceOnly?'disabled':''} onclick="useDevice(${d.width},${d.height},'${d.model.replace(/'/g,"\\'")}')">${d.referenceOnly?'REFERÊNCIA':'USAR'}</button></div>`).join('')||'<p class="muted">Nenhum dispositivo encontrado.</p>'}
function useDevice(w,h,name){$('widthInput').value=w;$('heightInput').value=h;updatePreview();showPage('studio');toast(`Referência ${name} carregada no Studio`)}
function ratio(w,h){if(!w||!h)return '—';let a=w,b=h;while(b){[a,b]=[b,a%b]}return `${w/a}:${h/a}`}
function updatePreview(){const w=+$('widthInput').value,h=+$('heightInput').value;$('ratioValue').textContent=ratio(w,h);$('previewText').textContent=`${w} × ${h}`;const ratioVal=w&&h?w/h:1.777;const screen=$('previewScreen');if(screen)screen.style.aspectRatio=`${w||16}/${h||9}`}
function selectedFit(){return document.querySelector('input[name="fitMode"]:checked')?.value!=='exact'}
function applyNative(w,h,dpi,fit){try{const result=BaiSheng.applyResolution(w,h,dpi,fit);toast(result);return result}catch(e){toast('Falha ao chamar o serviço Android.');return ''}}
function applySelected(){applyNative(selected.w,selected.h,selected.dpi,true)}
function applyStudio(){const w=+$('widthInput').value,h=+$('heightInput').value,dpi=+$('dpiInput').value||0;if(!Number.isInteger(w)||!Number.isInteger(h)||w<320||h<320){toast('Informe largura e altura válidas (mínimo 320).');return}applyNative(w,h,dpi,selectedFit())}
function restoreOriginal(){try{toast(BaiSheng.restoreOriginal())}catch(e){toast('Não foi possível restaurar. Verifique o Shizuku.')}}
function captureOriginal(){try{toast(BaiSheng.captureOriginal())}catch(e){toast('Falha ao salvar configuração original.')}}
function saveBubbleProfile(isLow){const w=+$('widthInput').value,h=+$('heightInput').value,dpi=+$('dpiInput').value||0;if(!Number.isInteger(w)||!Number.isInteger(h)||w<320||h<320){toast('Informe largura e altura válidas.');return}try{toast(BaiSheng.saveBubbleProfile(isLow,w,h,dpi))}catch(e){toast('Não foi possível salvar o perfil.')}}
function requestShizuku(){try{BaiSheng.requestShizuku();toast('Solicitação enviada ao Shizuku.')}catch(e){toast('Não foi possível solicitar autorização.')}}
function toggleBubble(enabled){try{const message=enabled?BaiSheng.startBubble():BaiSheng.stopBubble();toast(message);const actual=!!BaiSheng.isBubbleEnabled();$('bubbleToggle').checked=actual;$('bubbleToggleSettings').checked=actual}catch(e){$('bubbleToggle').checked=false;$('bubbleToggleSettings').checked=false;toast('Não foi possível alterar a bolha.')}}
function openOverlaySettings(){try{BaiSheng.openOverlaySettings()}catch(e){toast('Configuração indisponível.')}}
function refreshNativeState(){try{const connected=BaiSheng.getStatus();$('shizukuStatus').textContent=connected;const enabled=BaiSheng.isBubbleEnabled();$('bubbleToggle').checked=enabled;$('bubbleToggleSettings').checked=enabled}catch(e){}}
window.onNativeStatus=message=>{$('shizukuStatus').textContent=message;toast(message)};

function updateSensitivity() {
    const sx = $('sensX');
    const sy = $('sensY');
    const sxv = $('sensXVal');
    const syv = $('sensYVal');

    if (!sx || !sy) return;

    if (sxv) sxv.textContent = sx.value;
    if (syv) syv.textContent = sy.value;

    try {
        if (window.BaiSheng && BaiSheng.setSensitivity) {
            BaiSheng.setSensitivity(
                parseFloat(sx.value),
                parseFloat(sy.value)
            );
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

            if (
                !result ||
                result.toLowerCase().startsWith('erro') ||
                result.toLowerCase().startsWith('not_ready')
            ) {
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

document.addEventListener('DOMContentLoaded',()=>{renderQuick();renderPresets();renderDevices();refreshNativeState();
const sensX = $('sensX');
const sensY = $('sensY');
if (sensX) sensX.addEventListener('input', updateSensitivity);
if (sensY) sensY.addEventListener('input', updateSensitivity);
updateSensitivity();
['widthInput','heightInput'].forEach(id=>$(id).addEventListener('input',updatePreview));document.querySelectorAll('.mode-option input').forEach(r=>r.addEventListener('change',()=>document.querySelectorAll('.mode-option').forEach(el=>el.classList.toggle('selected',el.querySelector('input').checked))));updatePreview()});

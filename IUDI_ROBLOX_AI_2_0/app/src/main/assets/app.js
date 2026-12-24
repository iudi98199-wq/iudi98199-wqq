const $ = s => document.querySelector(s);
function apiUrl(path) {
  try {
    const base = window.AndroidBridge?.getApiBase?.() || "";
    return base ? base.replace(/\/+$/, "") + path : path;
  } catch { return path; }
}
const $$ = s => [...document.querySelectorAll(s)];
let messages = [];
let conversations = JSON.parse(localStorage.getItem("iudi_history") || "[]");
const offlineRequests = new Map();
const promptBox = $("#prompt"), conversation = $("#conversation"), welcome = $("#welcome");

function saveHistory() {
  if (!messages.length) return;
  const item = { id: Date.now(), title: (messages.find(m=>m.role==="user")?.content || "Nova conversa").slice(0,65), messages, date: new Date().toLocaleString("pt-BR") };
  conversations.unshift(item); conversations = conversations.slice(0,30);
  localStorage.setItem("iudi_history", JSON.stringify(conversations));
}
function escapeHtml(s) { return s.replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c])); }
function formatText(text) {
  // Renderiza blocos de código e texto simples sem interpretar HTML enviado pela IA.
  const chunks = text.split(/```([\\w-]*)\\n?([\\s\\S]*?)```/g);
  let out = "";
  for (let i=0;i<chunks.length;i+=3) {
    if (chunks[i]) out += escapeHtml(chunks[i]).replace(/`([^`]+)`/g,"<code>$1</code>");
    if (chunks[i+2] !== undefined) out += `<pre><code>${escapeHtml(chunks[i+2])}</code></pre>`;
  }
  return out;
}
function renderMessage(role, content, pending=false) {
  const el = document.createElement("div"); el.className = `message ${role}`;
  const avatar = role==="user" ? "IU" : "✦";
  el.innerHTML = `<div class="msg-avatar">${avatar}</div><div class="bubble">${pending ? "Pensando..." : formatText(content)}${role==="assistant"&&!pending?'<div class="msg-actions"><button class="copy-btn">Copiar resposta</button></div>':""}</div>`;
  if (role==="assistant"&&!pending) {
    el.querySelector(".copy-btn").addEventListener("click",()=>navigator.clipboard.writeText(content).then(()=>{el.querySelector(".copy-btn").textContent="Copiado ✓"}).catch(()=>{}));
    const actions=el.querySelector(".msg-actions");
    const txt=document.createElement("button"); txt.textContent="Baixar .txt";
    txt.onclick=()=>downloadText("resposta-iudi.txt",content);
    actions.appendChild(txt);
    const lua=document.createElement("button"); lua.textContent="Extrair .lua";
    lua.onclick=()=>{
      const blocks=[...content.matchAll(/```(?:lua|luau)?\s*\n([\s\S]*?)```/gi)].map(m=>m[1].trim());
      if(!blocks.length){lua.textContent="Nenhum bloco Luau";return;}
      downloadText("script-iudi.lua",blocks.join("\n\n"));
    };
    actions.appendChild(lua);
  }
  conversation.appendChild(el); conversation.scrollTop = conversation.scrollHeight;
  return el;
}
function downloadText(filename, text) {
  const blob = new Blob([text], {type:"text/plain;charset=utf-8"});
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url; a.download = filename; a.click();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
}
function startChat() {
  if (messages.length) saveHistory();
  messages=[]; conversation.innerHTML=""; conversation.classList.remove("has-messages"); welcome.style.display="block";
  promptBox.value=""; promptBox.focus();
}
async function sendMessage(value) {
  const content=(value ?? promptBox.value).trim(); if(!content) return;
  welcome.style.display="none"; conversation.classList.add("has-messages");
  messages.push({role:"user",content}); renderMessage("user",content);
  promptBox.value=""; promptBox.style.height="auto"; $("#sendBtn").disabled=true;
  const pending=renderMessage("assistant","",true);
  try {
    let answer;
    if(window.AndroidBridge?.isOfflineModelReady?.()){
      answer=await generateOfflineResponse();
    }else{
      const base=window.AndroidBridge?.getApiBase?.() || "";
      if(!base) throw new Error("O modelo offline não está baixado e o servidor não foi configurado. Abra Configurações para baixar o modelo.");
      const res=await fetch(apiUrl("/api/chat"),{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({messages})});
      const data=await res.json();
      if(!res.ok) throw new Error(data.error || "Não foi possível conectar à IA.");
      answer=data.answer;
    }
    pending.remove(); messages.push({role:"assistant",content:answer}); renderMessage("assistant",answer);
  } catch(err) {
    pending.remove(); const msg=`Não consegui obter uma resposta: ${err.message}\n\nConfira o status do modelo offline em Configurações ou a conexão com o servidor.`;
    messages.push({role:"assistant",content:msg}); renderMessage("assistant",msg);
  } finally { $("#sendBtn").disabled=false; promptBox.focus(); }
}
function generateOfflineResponse() {
  return new Promise((resolve,reject)=>{
    const id=`offline-${Date.now()}-${Math.random().toString(36).slice(2)}`;
    offlineRequests.set(id,{resolve,reject});
    try { window.AndroidBridge.generateOffline(id,JSON.stringify(messages.slice(-6))); }
    catch(err) { offlineRequests.delete(id); reject(err); }
  });
}
window.onOfflineAIResponse=(id,response)=>{
  const request=offlineRequests.get(id); if(!request)return;
  offlineRequests.delete(id); request.resolve(response);
};
window.onOfflineAIError=(id,error)=>{
  const request=offlineRequests.get(id); if(!request)return;
  offlineRequests.delete(id); request.reject(new Error(error));
};
function refreshOfflineModelStatus() {
  if(!window.AndroidBridge?.getOfflineModelStatus)return;
  const ready=window.AndroidBridge.isOfflineModelReady();
  const status=window.AndroidBridge.getOfflineModelStatus();
  $("#offlineModelStatus").textContent=status;
  $("#offlineModelTag").textContent=ready?"Pronto":"Offline";
  $("#offlineModelTag").style.background=ready?"#173b2d":"#3a2c20";
  $("#offlineModelTag").style.color=ready?"#83e4b3":"#f1c078";
  $("#downloadOfflineModel").textContent=ready?"Modelo offline pronto":"Baixar modelo offline (~400 MB)";
  $("#downloadOfflineModel").disabled=ready;
}
window.onOfflineModelProgress=(_progress,status)=>{
  $("#offlineModelStatus").textContent=status;
  $("#offlineModelTag").textContent="Baixando";
  $("#downloadOfflineModel").textContent="Download em andamento…";
  $("#downloadOfflineModel").disabled=true;
};
window.onOfflineModelReady=status=>{
  refreshOfflineModelStatus();
  if(status) $("#offlineModelStatus").textContent=status;
  checkStatus();
};
window.onOfflineModelError=status=>{
  $("#offlineModelStatus").textContent=status;
  $("#offlineModelTag").textContent="Erro";
  $("#downloadOfflineModel").textContent="Tentar baixar novamente";
  $("#downloadOfflineModel").disabled=false;
};
function showView(name) {
  $$(".view").forEach(v=>v.classList.remove("active"));
  $(`#${name}View`).classList.add("active");
  $$(".nav-item[data-view]").forEach(b=>b.classList.toggle("active",b.dataset.view===name));
  $("#pageName").textContent=({chat:"Assistente IA",tools:"Ferramentas",history:"Histórico"})[name];
  $("#sidebar").classList.remove("open");
  if(name==="history") renderHistory();
}
function renderHistory() {
  const root=$("#historyList"); root.innerHTML="";
  if(!conversations.length){root.innerHTML='<div class="empty-history">Nenhuma conversa salva ainda. Comece uma criação no Assistente IA.</div>';return;}
  conversations.forEach(c=>{
    const row=document.createElement("div");row.className="history-entry";
    row.innerHTML=`<div><b>${escapeHtml(c.title)}</b><small>${escapeHtml(c.date||"Conversa salva")}</small></div><button>Abrir conversa</button>`;
    row.querySelector("button").onclick=()=>{messages=c.messages||[];conversation.innerHTML="";welcome.style.display="none";conversation.classList.add("has-messages");messages.forEach(m=>renderMessage(m.role,m.content));showView("chat");};
    root.appendChild(row);
  });
}
async function checkStatus() {
  try {
    const r=await fetch(apiUrl("/api/status")); const d=await r.json();
    if(window.AndroidBridge?.isOfflineModelReady?.()){
      $("#statusDot").style.background="#55d69a";
      $("#statusTitle").textContent="IA offline pronta";
      $("#statusText").textContent="Modelo local · sem internet";
      $("#modalStatus").textContent="Modelo local pronto · funciona offline";
      $("#modalTag").textContent="Offline";
      $("#modalTag").style.background="#173b2d";$("#modalTag").style.color="#83e4b3";
      refreshOfflineModelStatus();
      return;
    }
    const ready=d.configured;
    $("#statusDot").style.background=ready?"#55d69a":"#e4aa4b";
    $("#statusTitle").textContent=ready?"IA configurada":"IA não configurada";
    $("#statusText").textContent=ready?`Modelo: ${d.model}`:"Configure a chave no servidor";
    $("#modalStatus").textContent=ready?`Conectada · ${d.model}`:"Chave de API não encontrada no servidor";
    $("#modalTag").textContent=ready?"Conectada":"Pendente";
    $("#modalTag").style.background=ready?"#173b2d":"#3a2c20";$("#modalTag").style.color=ready?"#83e4b3":"#f1c078";
  } catch {
    if(window.AndroidBridge?.isOfflineModelReady?.()){
      $("#statusDot").style.background="#55d69a";
      $("#statusTitle").textContent="IA offline pronta";
      $("#statusText").textContent="Modelo local · sem internet";
      $("#modalStatus").textContent="Modelo local pronto · funciona offline";
      $("#modalTag").textContent="Offline";
      $("#modalTag").style.background="#173b2d";$("#modalTag").style.color="#83e4b3";
    }else{
      $("#statusTitle").textContent="IA não configurada";$("#statusText").textContent="Baixe o modelo offline";
      $("#modalStatus").textContent="Servidor indisponível";
      $("#modalTag").textContent="Offline";
    }
    refreshOfflineModelStatus();
  }
}
$("#sendBtn").addEventListener("click",()=>sendMessage());
promptBox.addEventListener("keydown",e=>{if(e.key==="Enter"&&!e.shiftKey){e.preventDefault();sendMessage();}});
promptBox.addEventListener("input",()=>{promptBox.style.height="auto";promptBox.style.height=Math.min(promptBox.scrollHeight,130)+"px";});
$("#newChat").onclick=startChat;
$$(".nav-item[data-view]").forEach(b=>b.onclick=()=>showView(b.dataset.view));
$$(".suggestion").forEach(b=>b.onclick=()=>sendMessage(b.dataset.prompt));
$$(".tool-card").forEach(b=>b.onclick=()=>{showView("chat");sendMessage(b.dataset.prompt);});
$("#settingsBtn").onclick=$("#topSettings").onclick=()=>{$("#settingsModal").classList.add("open");checkStatus();};
$("#closeSettings").onclick=()=>$("#settingsModal").classList.remove("open");
$("#settingsModal").addEventListener("click",e=>{if(e.target.id==="settingsModal")$("#settingsModal").classList.remove("open");});
$("#checkConnection").onclick=checkStatus;
$("#downloadOfflineModel").onclick=()=>{
  if(!window.AndroidBridge?.downloadOfflineModel){
    $("#offlineModelStatus").textContent="Este recurso precisa do aplicativo Android.";
    return;
  }
  $("#offlineModelStatus").textContent="Preparando download (~400 MB)...";
  $("#downloadOfflineModel").disabled=true;
  window.AndroidBridge.downloadOfflineModel();
};
$("#menuBtn").onclick=()=>$("#sidebar").classList.toggle("open");
window.addEventListener("beforeunload",saveHistory);
checkStatus();
refreshOfflineModelStatus();
// Launcher: delega a abertura do Roblox ao sistema operacional.
$("#launchRoblox").addEventListener("click",()=>{
  const status=$("#launcherStatus");
  const isAndroid=/Android/i.test(navigator.userAgent);
  status.textContent="Solicitando abertura do Roblox...";
  if(isAndroid){
    window.location.href="roblox://";
    setTimeout(()=>{status.textContent="Se o Roblox não abriu, verifique se está instalado. Você também pode abrir a página oficial.";},1800);
  } else {
    window.open("https://www.roblox.com/home","_blank","noopener");
    status.textContent="Página oficial do Roblox aberta em outra aba. Escolha uma experiência por lá.";
  }
});

// Assistente flutuante arrastável dentro da janela do IUDI.
const floatPanel=$("#floatingAssistant"), floatHead=$("#floatHead");
$("#floatToggle").onclick=()=>floatPanel.classList.toggle("open");
$("#floatClose").onclick=()=>floatPanel.classList.remove("open");
$("#floatSend").onclick=()=>{
  const q=$("#floatPrompt").value.trim();
  if(!q)return;
  floatPanel.classList.remove("open");
  showView("chat");
  sendMessage(q);
  $("#floatPrompt").value="";
};
let dragState=null;
floatHead.addEventListener("pointerdown",e=>{
  if(e.target.closest("button"))return;
  const rect=floatPanel.getBoundingClientRect();
  dragState={x:e.clientX-rect.left,y:e.clientY-rect.top};
  floatHead.setPointerCapture(e.pointerId);
});
floatHead.addEventListener("pointermove",e=>{
  if(!dragState)return;
  const left=Math.max(6,Math.min(window.innerWidth-floatPanel.offsetWidth-6,e.clientX-dragState.x));
  const top=Math.max(6,Math.min(window.innerHeight-floatPanel.offsetHeight-6,e.clientY-dragState.y));
  floatPanel.style.left=left+"px";floatPanel.style.top=top+"px";
  floatPanel.style.right="auto";floatPanel.style.bottom="auto";
});
floatHead.addEventListener("pointerup",()=>dragState=null);
floatHead.addEventListener("pointercancel",()=>dragState=null);

$$(".library-grid button[data-file]").forEach(btn=>btn.addEventListener("click",()=>{
  const filename=btn.dataset.file;
  const prompts={
    "leaderstats.server.lua":"Explique como instalar o exemplo Leaderstats da biblioteca Luau e como expandir com salvamento seguro usando DataStoreService.",
    "checkpoint.server.lua":"Explique como montar no Roblox Studio o sistema de checkpoints da biblioteca Luau, incluindo a estrutura de pastas.",
    "sprint.localscript.lua":"Explique como instalar e testar o exemplo de sprint da biblioteca Luau e como validar movimento no servidor.",
    "remoteevent-security.md":"Explique detalhadamente o checklist de segurança de RemoteEvents e mostre exemplos defensivos."
  };
  showView("chat"); sendMessage(prompts[filename] || `Explique o arquivo ${filename}.`);
}));

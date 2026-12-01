"use strict";
const savedKey = "leeds-campus-hub:deadlines:v1";
const samples = [
  {module:"COMP2850", title:"Portfolio 1.9 · Individual demonstration", due:"2026-12-11T14:00:00Z", url:"https://www.gradescope.com/courses/1371548/assignments/9121484/submissions/new"},
  {module:"COMP Level 2", title:"January Project · Group presentation", due:"2026-12-11T17:00:00Z", url:"https://www.gradescope.com/courses/1440903/assignments/9076664/submissions/new"}
];
function safeLink(value) {
  try { const u = new URL(value); return u.protocol === "https:" && !u.username && !u.password; }
  catch { return false; }
}
function personalEntries() {
  const raw = JSON.parse(localStorage.getItem(savedKey) || "[]");
  if (!Array.isArray(raw)) throw new Error("Invalid entries");
  return raw.filter(x => typeof x?.module === "string" && typeof x.title === "string"
    && Number.isFinite(Date.parse(x.due)) && safeLink(x.url));
}
function lines() {
  let personal = [];
  try { personal = personalEntries(); }
  catch { const field = document.querySelector("#planner-feedback"); if(field) field.textContent = "Saved entries could not be read in this browser."; }
  return [...samples.map(x=>({...x,source:"Gradescope snapshot · 2 Dec 2026"})),...personal.map(x=>({...x,source:"Personal entry · This browser"}))]
    .sort((a,b)=>Date.parse(a.due)-Date.parse(b.due));
}
function el(tag,text,style) {
  const node=document.createElement(tag); node.textContent=text; if(style) node.className=style; return node;
}
function labelTime(due,zone) {
  return new Intl.DateTimeFormat("en-GB",{timeZone:zone,day:"numeric",month:"short",year:"numeric",hour:"2-digit",minute:"2-digit",timeZoneName:"short"}).format(new Date(due));
}
function render() {
  const rows=lines(), home=document.querySelector("#next-deadline"), list=document.querySelector("#deadline-list");
  if(home) {
    home.replaceChildren();
    const next=rows.find(x=>Date.parse(x.due)>=Date.now());
    if(next) home.append(el("p",next.module,"metadata"),el("h3",next.title),el("p",labelTime(next.due,"Europe/London")+" · Leeds"));
    else home.append(el("h3","No upcoming deadlines"),el("p","Add a future date in the planner."));
  }
  if(!list) return;
  list.replaceChildren();
  for(const x of rows) {
    const card=el("article","","planner-entry"),link=el("a","Open submission page ↗");
    link.href=x.url;
    const local=Intl.DateTimeFormat().resolvedOptions().timeZone;
    card.append(el("p",x.module,"metadata"),el("h3",x.title),el("p","Leeds · "+labelTime(x.due,"Europe/London")));
    if(local!=="Europe/London") card.append(el("p","Your time ("+local+") · "+labelTime(x.due,local)));
    card.append(link,el("p",x.source,"source-line"));list.append(card);
  }
}
const form=document.querySelector("#deadline-form");
if(form) form.addEventListener("submit",event=>{
  event.preventDefault();
  const values=new FormData(form), module=values.get("module").trim(), title=values.get("title").trim();
  const dueText=values.get("due"), offset=values.get("offset"), url=values.get("url").trim();
  const feedback=document.querySelector("#planner-feedback");
  const localDate=new Date(dueText+"Z");
  if(!module || !title) {feedback.textContent="Enter the module and assignment name.";return;}
  if(!["+00:00","+01:00","+08:00"].includes(offset) || !Number.isFinite(localDate.getTime()) ||
      localDate.toISOString().slice(0,16)!==dueText) {feedback.textContent="Choose a valid date, time and time zone.";return;}
  if(!safeLink(url)) {feedback.textContent="Enter an HTTPS submission link.";return;}
  const due=new Date(dueText+offset).toISOString();
  try {localStorage.setItem(savedKey,JSON.stringify([...personalEntries(),{module,title,due,url}]));}
  catch {feedback.textContent="The browser could not save this entry.";return;}
  form.reset();render();feedback.textContent="Deadline saved in this browser.";
});
window.addEventListener("storage",e=>{if(e.key===savedKey) render();});
render();

// Invalidating a storage generation also stops old cleanup callbacks and
// in-flight answer requests from recreating a signed-out account's drafts.
let generation=0;
export const practiceStorageGeneration=()=>generation;
export function readPracticeLocal(key){try{return JSON.parse(sessionStorage.getItem(key)||'null');}catch{return null;}}
export function putPracticeLocal(key,value,writerGeneration){
  if(writerGeneration!==generation)return false;
  try{sessionStorage.setItem(key,JSON.stringify(value));return true;}catch{return false;}
}
export function removePracticeLocal(key){try{sessionStorage.removeItem(key);}catch{}}
export function clearPracticeLocal(){
  generation++;
  try{for(const key of Object.keys(sessionStorage))if(key.startsWith('question.draft.')||key.startsWith('question.clock.')||key==='question.pendingSelected'||key==='question.pendingCreate')sessionStorage.removeItem(key);}catch{}
}

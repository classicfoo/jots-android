const article=document.querySelector('article');
function inline(block,source){
  let start=0
  for(const m of source.matchAll(/\*\*([^*]+)\*\*|\*([^*]+)\*|`([^`]+)`|\[([^\[\]]{1,1024})\]\((https?:\/\/[^\s)]+)\)/gi)){
    block.append(source.slice(start,m.index))
    const el=document.createElement(m[1]?'strong':m[2]?'em':m[3]?'code':'a')
    el.textContent=m[1]||m[2]||m[3]||m[4]
    if(m[5]){el.href=m[5];el.rel='noopener noreferrer';el.target='_blank'}
    block.append(el)
    start=m.index+m[0].length
  }
  block.append(source.slice(start))
}
function pipeCells(line){
  if(!line.includes('|'))return null
  const cells=[]
  let value=''
  const text=line.trim()
  for(let i=0;i<text.length;i++){
    const ch=text[i]
    if(ch==='\\'&&text[i+1]==='|'){value+='|';i++}
    else if(ch==='\\'&&text[i+1]==='\\'){value+='\\\\';i++}
    else if(ch==='|'){cells.push(value.trim());value=''}
    else value+=ch
  }
  if(!cells.length)return null
  cells.push(value.trim())
  if(text.startsWith('|'))cells.shift()
  if(cells[cells.length-1]==='')cells.pop()
  return cells.length?cells:null
}
function renderTable(lines,index){
  const header=pipeCells(lines[index])
  const rule=pipeCells(lines[index+1]||'')
  if(!header||!rule||header.length!==rule.length||!rule.every(s=>/^:?-{3,}:?$/.test(s)))return 0
  const rows=[header]
  let end=index+2
  for(;end<lines.length;end++){
    const cells=pipeCells(lines[end])
    if(!cells)break
    if(cells.length!==header.length)return 0
    rows.push(cells)
  }
  const wrap=document.createElement('div')
  wrap.className='tableScroll'
  wrap.tabIndex=0
  wrap.setAttribute('role','region')
  wrap.setAttribute('aria-label','Markdown table')
  const table=document.createElement('table')
  const head=table.createTHead(),body=table.createTBody()
  rows.forEach((values,r)=>{
    const tr=(r?body:head).insertRow()
    values.forEach((value,c)=>{
      const cell=document.createElement(r?'td':'th')
      if(!r)cell.scope='col'
      if(rule[c].endsWith(':'))cell.className=rule[c].startsWith(':')?'center':'right'
      inline(cell,value)
      tr.append(cell)
    })
  })
  wrap.append(table)
  article.append(wrap)
  return end
}
function renderFence(lines,index,opening){
  const marker=opening[1]
  const closing=new RegExp('^ {0,3}'+marker[0]+'{'+marker.length+',}\\s*$')
  let end=index+1
  while(end<lines.length&&!closing.test(lines[end]))end++
  const pre=document.createElement('pre')
  const code=document.createElement('code')
  code.textContent=end===lines.length?lines.slice(index).join('\n'):lines.slice(index+1,end).join('\n')
  pre.tabIndex=0
  pre.append(code)
  article.append(pre)
  return end+1
}
function renderList(lines,index){
  const ordered=/^ {0,3}(\d{1,9})[.)][ \t]+(.*)$/
  const task=/^ {0,3}[-*+]\s+\[([ xX])\](?:[ \t]+(.*)|$)/
  const first=lines[index].match(ordered)
  if(!first&&!task.test(lines[index]))return 0
  const list=document.createElement(first?'ol':'ul')
  if(first)list.start=Number(first[1])
  else list.className='tasks'
  while(index<lines.length){
    const match=lines[index].match(first?ordered:task)
    if(!match)break
    const item=document.createElement('li')
    if(!first){
      const box=document.createElement('input')
      box.type='checkbox'
      box.disabled=true
      box.checked=match[1]!==' '
      box.setAttribute('aria-label',match[2]||'Task')
      item.append(box)
    }
    inline(item,match[2]||'')
    list.append(item)
    index++
  }
  article.append(list)
  return index
}
function render(value){
  const article=document.querySelector('article')
  article.replaceChildren()
  if(value.split('\n',5001).length>5000){
    article.textContent=value
    return
  }
  const lines=value.split('\n')
  for(let i=0;i<lines.length;i++){
    const line=lines[i]
    const fence=line.match(/^ {0,3}(`{3,}|~{3,})/)
    if(fence){i=renderFence(lines,i,fence)-1;continue}
    const h1=line.match(/^ {0,3}#([ \t].*)$/)
    const label=h1?.[1].replace(/[ \t]+#+[ \t]*$/,'').trim()
    if(label){
      const heading=document.createElement('h1')
      inline(heading,label)
      article.append(heading)
      continue
    }
    const afterList=renderList(lines,i)
    if(afterList){i=afterList-1;continue}
    if(line.includes('|')){
      const end=renderTable(lines,i)
      if(end){i=end-1;continue}
    }
    const prefix=line.match(/^(#{2,6}|[-*]|>) /)?.[1]
    const block=document.createElement(prefix?.startsWith('#')?'h'+prefix.length:prefix==='>'?'blockquote':'p')
    const source=prefix?line.slice(prefix.length+1):line
    if(prefix==='-'||prefix==='*')block.append('• ')
    inline(block,source)
    article.append(block)
  }
}

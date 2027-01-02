'use strict';

const WORDS = {
  en: {
    password: 'Password', enter: 'Sign in', wrong: 'That password is not right.',
    forgot: 'To get a new password, run this in the server console:',
    choose: 'Choose the server version', chooseHelp: 'The container installs what you choose at the next restart, and at every one after it.',
    minecraft: 'Minecraft', build: 'Paper build', alwaysLatest: 'Always the newest stable', newestOf: 'Always the newest', running: 'running now',
    keepChoice: 'Save choice', atNext: (v, b) => `The next restart installs Paper ${v}` + (b ? `, build ${b}.` : ', newest build.'), chosen: 'Saved.',
    atLatest: 'Any restart can move the server to the newest stable Minecraft by itself.',
    oneWay: v => `The worlds change to ${v} for good and cannot go back. Make a backup of the server folder first.`, haveBackup: 'I have a backup of the worlds',
    unstableHelp: 'This build is not stable yet, so it can have serious problems.', whatChanged: 'What changed in the builds',
    noControl: 'To choose the version here, the container needs one more setting. The Docker part of Pluginarr’s README explains it.',
    views: { mine: 'Installed', discover: 'Discover', settings: 'Settings' }, searchFor: 'Search plugins', searching: 'Searching…', searchButton: 'Search',
    category: 'Category', categories: { '': 'All', admin: 'Administration', protection: 'Protection', economy: 'Economy', chat: 'Chat', gameplay: 'Gameplay', games: 'Minigames', worlds: 'Worlds', travel: 'Travel', speed: 'Performance' },
    order: 'Order', orders: { '': 'Best first', downloads: 'Most downloads', updated: 'Recently updated' },
    fits: 'Version', fitsOptions: m => [['', `Only for ${m}`], ['1', 'Any version']],
    install: 'Install', have: 'Installed', pending: 'Starts at the next restart', pages: 'Pages', previous: 'Previous', next: 'Next', pageOf: (a, b) => `Page ${a} of ${b}`,
    downloads: n => `${n} downloads`, by: a => `by ${a}`, noResults: 'No plugin was found. Try other words or any version.',
    siteFailed: s => `${s} did not answer, so its plugins are missing.`, updatedAgo: a => `updated ${a}`,
    willInstall: (v, a) => `Version ${v}, published ${a}`, noneFits: (m, h) => `No version declares ${m}.` + (h ? ` The newest it declares is ${h}.` : ''),
    wasInstalled: (n, v) => `${n} ${v} was installed. It starts at the next restart.`, findMissing: n => `Look for ${n}`,
    own: 'Add your own plugin', ownFile: 'Plugin file', ownPick: 'Choose files', ownDrop: 'Or drag .jar files onto any part of this page.', ownHelp: 'A plugin you already have is replaced, and its old version is kept.',
    ownPage: 'GitHub repository', ownPageHelp: 'For a plugin with releases on GitHub, public or private. Updates then come from there. A private one needs a token that can read it, under Settings.', privateRepo: 'Private',
    dropHere: 'Drop the .jar files to install them', uploading: (n, a, b) => b > 1 ? `Sending ${n} (${a} of ${b})…` : `Sending ${n}…`, notJar: 'Only .jar files can be installed.', tooLarge: 'The file is larger than 100 MB.', waitCheck: 'Wait until the check ends.',
    took: r => r.same ? `${r.name} ${r.version} is already installed.` : r.replaces ? `${r.name} goes from ${r.replaces} to ${r.version} at the next restart.` : `${r.name} ${r.version} was installed. It starts at the next restart.`,
    followed: n => `${n} was already installed. Its updates now come from this repository.`,
    links: { wiki: 'Documentation', issues: 'Report a problem', discord: 'Discord' }, trust: 'A plugin can do anything on the server. Install only the ones you trust.',
    loading: 'Loading…', progress: (a, b) => b ? `Checking plugin ${Math.min(a + 1, b)} of ${b}` : 'Checking…', checkFailed: e => `The check failed: ${translated(e)}`,
    restartNow: 'Restart now', restartAsk: 'Everyone is disconnected and the server restarts in 10 seconds.',
    restartOff: 'Pluginarr can only stop the server. Something else has to start it again, such as Docker with the restart rule “unless-stopped”. Without that, the server stays off.',
    restartAllow: 'It starts again by itself, turn the button on', restartRow: 'Restart from this page and through MCP', on: 'On', off: 'Off',
    goingDown: 'The server is restarting', goingDownHelp: 'This page comes back by itself. A server with many plugins takes a minute or two.',
    stillDown: 'The server has not come back yet. Check that its container is running.', cameBack: 'The server is back.',
    states: { disabled: 'Turned off by an error or by itself', not_loaded: 'Not loaded. If the file is new, restart the server.' },
    errors: n => n === 1 ? '1 error since the start' : `${n} errors since the start`, errorsTitle: 'Errors since the server started',
    otherErrors: 'Other server errors', otherHelp: 'The log does not say which plugin they come from.', times: n => `${n} times`, trace: 'Technical details',
    noLog: 'The server log could not be read, so only stopped plugins are shown.',
    changes: { update: 'What changed', not_for_this_server: 'What changed, not for this server yet', installed: 'Notes for the installed version' },
    noNotes: 'The authors wrote no notes for this version.', noChanges: 'There are no notes for this plugin.', leftOut: n => `and ${n} earlier versions`, whole: 'See on the page',
    check: 'Check now', checking: 'Checking…', restart: 'Restart server',
    checked: t => `Checked ${t}`, never: 'The first check is running. It takes up to a minute.',
    newestBuild: 'newest build', newerBuild: n => `build ${n} is available`,
    waitingTitle: n => n === 1 ? '1 plugin changes at the next restart.' : `${n} plugins change at the next restart.`,
    upgradeTitle: 'Can the server move to a newer Minecraft?',
    noNewer: v => `${v} is the newest version Paper has.`,
    image: v => `This Docker image has VERSION set to ${v}, so any restart can move the server to the newest version by itself. Set VERSION to the version you want to stay on.`,
    verdict: {
      ready: 'Yes. Every plugin declares support for it.',
      ready_after_updates: 'Yes, after updating the plugins below.',
      wait: 'Better wait. Some plugins do not declare support for it yet.',
      check_unknown: 'Perhaps. Test the plugins that could not be checked first.',
      server_not_stable: 'Not yet. Paper’s builds for it are less finished than the ones you take.',
      needs_java: j => `Not with this Java. It needs Java ${j}.`,
      no_server_build: 'Paper has no build for it.',
    },
    groups: { not_declared: 'No support declared', after_update: 'After an update', unknown: 'Could not check', ready: 'Ready' },
    upTo: v => `up to ${v}`, show: 'Show plugins', hide: 'Hide plugins',
    plugins: 'Plugins', find: 'Search', anyValue: 'All', clear: 'Clear filters', found: (a, b) => a === b ? `${b} plugins` : `${a} of ${b} plugins`,
    filters: { state: 'State', code: 'Code', site: 'Site', channel: 'Takes' },
    stateFilters: { updates: 'With an update', problems: 'With errors', waiting: 'Changes at the next restart', current: 'Up to date', ignored: 'Updates ignored', lost: 'Page not confirmed' },
    sites: { modrinth: 'Modrinth', hangar: 'Hangar', github: 'GitHub', spigot: 'SpigotMC', none: 'None' },
    columns: { name: 'Plugin', version: 'Installed', state: 'State', code: 'Code', license: 'Licence', site: 'Site', channel: 'Takes', supports: 'Supports up to', published: 'Published', rule: 'Update rule', errors: 'Errors', file: 'File' },
    pickColumns: 'Columns', resetColumns: 'Reset columns', earlierColumn: c => `Move ${c} earlier`, laterColumn: c => `Move ${c} later`, sortBy: 'Sort by', ascending: 'Ascending', descending: 'Descending', actions: 'Actions',
    sourceAvailable: 'You can read the code, but the licence does not let everyone use, change and share it. That is why it does not count as open source.',
    channel: 'Versions to take', channels: { stable: 'Stable', beta: 'Beta', alpha: 'Alpha' }, channelGeneral: name => `General choice (${name})`, channelNone: 'none for this server',
    channelAll: 'For all plugins', channelPaper: 'Paper itself has its own choice, beside the server version.',
    channelMeans: { stable: 'Finished versions only', beta: 'Stable, and versions still being tested', alpha: 'Everything, development builds too' },
    channelHelp: 'Betas and above all alphas can have serious problems. With automatic updates they also install by themselves.',
    channelOwn: n => n === 1 ? '1 plugin has its own choice.' : `${n} plugins have their own choice.`, channelEvery: 'Use the general choice in all', channelEveryDone: 'Every plugin now follows the general choice.',
    paperChannel: 'Paper builds to take', paperChannelHelp: 'This decides which versions you can choose here. “Always the newest stable” stays on stable builds.',
    fork: 'Fork', forkShow: 'Choose a fork', forkHelp: 'A fork is a copy of the plugin that other people changed. Its updates then come from them, so choose only one you trust.',
    forkOf: s => `The updates come from a fork. The original is ${s}.`, forkBack: 'Go back to the original', forkUse: 'Use this fork', forkNone: 'No forks were found on GitHub.',
    forkNoFile: 'no version to install', forkPage: 'Or the page of another fork', forkUsed: 'The fork’s version now shows as an update.', forkLeft: 'The updates come from the original again.', stars: n => n === 1 ? '1 star' : `${n} stars`,
    appearance: 'Appearance', theme: 'Theme', themes: { '': 'Same as the system', light: 'Light', dark: 'Dark' }, access: 'Access',
    githubLimit: at => `GitHub takes no more requests until ${at}. Until then its plugins show what was known before.`, githubToken: 'GitHub token', githubAdd: 'Add a token under Settings',
    githubHelp: 'Without a token, GitHub allows 60 requests an hour from your address. With one, 5,000. For public plugins it needs no permissions. To install from a private repository, choose “Only select repositories”, pick it, and give “Contents” read-only access.', githubMake: 'Create a token on GitHub',
    githubHas: 'A token is in use.', githubSaved: 'The token is saved.', githubGone: 'The token was removed.', remove: 'Remove', noFile: v => `${v} has no file to install on its page. If it was just published, the file can take a few minutes, and this page looks again by itself.`,
    updateAll: 'Update all', update: 'Update', get: 'Open page', cancel: 'Cancel', details: 'Details', close: 'Close',
    current: 'Up to date', atRestart: v => `${v} at the next restart`, ignored: 'Updates ignored',
    notHere: (v, m) => `${v} exists, but does not declare ${m}`, noSupport: m => `Does not declare ${m}`,
    open: { open: 'Open source', source_available: 'Public code, not an open licence', closed: 'Closed source', unknown: 'Not known' },
    code: 'Source code', page: 'Plugin page', noPage: 'No page was found', guess: t => `Perhaps “${t}”. Is that right?`,
    yes: 'Yes, it is', failed: e => `Could not check: ${translated(e)}`,
    rule: 'Updates', rules: { default: 'Follow the general rule', auto: 'Install automatically', notify: 'Only tell me', ignore: 'Ignore' },
    source: 'Page on Modrinth, Hangar, GitHub or SpigotMC', save: 'Save', search: 'Search again',
    earlier: 'Earlier version', back: 'Go back to it',
    settings: 'Settings', general: 'General rule for updates',
    generalHelp: 'Automatic updates only use pages that are certain and versions that declare your Minecraft version. They are applied at the next restart.',
    mcp: 'MCP server address', mcpHelp: 'Add this address as a connector in Claude or in another MCP client, and sign in with this page’s password.',
    key: 'Key for clients that cannot sign in', newKey: 'Create a key', replaceKey: 'Replace the key',
    keyOnce: 'Copy it now. It is not shown again. Send it as “Authorization: Bearer …”.', copy: 'Copy', copied: 'Copied.',
    pass: 'Change the password', passNow: 'Current password', passNew: 'New password (at least 12 characters)', passAgain: 'New password again',
    passHelp: 'Everyone else is signed out, and MCP clients such as Claude have to connect again.', passSave: 'Change password',
    passDone: 'The password was changed.', passDiffer: 'The two new passwords are different.',
    problems: { wrong_current: 'The current password is not right.', password_length: 'The new password needs 12 to 200 characters.', too_many: 'Too many tries. Wait 15 minutes.' },
    language: 'Language', leave: 'Sign out', offline: 'The server did not answer. Try again.',
    done: (n, v) => `${n} ${v} was downloaded.`, notDone: (n, p) => `${n}: ${translated(p)}`, nothing: 'Nothing here.',
    none: 'There was nothing to update.',
  },
  pt: {
    password: 'Palavra-passe', enter: 'Entrar', wrong: 'A palavra-passe não está certa.',
    forgot: 'Para teres uma palavra-passe nova, corre isto na consola do servidor:',
    choose: 'Escolher a versão do servidor', chooseHelp: 'O contentor instala o que escolheres no próximo reinício, e em todos os seguintes.',
    minecraft: 'Minecraft', build: 'Build do Paper', alwaysLatest: 'Sempre a mais recente estável', newestOf: 'Sempre a mais recente', running: 'a correr agora',
    keepChoice: 'Guardar escolha', atNext: (v, b) => `O próximo reinício instala o Paper ${v}` + (b ? `, build ${b}.` : ', build mais recente.'), chosen: 'Guardado.',
    atLatest: 'Qualquer reinício pode subir o servidor sozinho para o Minecraft estável mais recente.',
    oneWay: v => `Os mundos passam para a ${v} de vez e não podem voltar atrás. Faz primeiro uma cópia da pasta do servidor.`, haveBackup: 'Tenho uma cópia dos mundos',
    unstableHelp: 'Esta build ainda não é estável, por isso pode ter problemas graves.', whatChanged: 'O que mudou nas builds',
    noControl: 'Para escolher a versão aqui, o contentor precisa de mais uma definição. A parte do Docker no README do Pluginarr explica qual.',
    views: { mine: 'Instalados', discover: 'Descobrir', settings: 'Definições' }, searchFor: 'Pesquisar plugins', searching: 'A pesquisar…', searchButton: 'Pesquisar',
    category: 'Categoria', categories: { '': 'Todas', admin: 'Administração', protection: 'Proteção', economy: 'Economia', chat: 'Chat', gameplay: 'Jogabilidade', games: 'Minijogos', worlds: 'Mundos', travel: 'Transportes', speed: 'Desempenho' },
    order: 'Ordem', orders: { '': 'Melhores primeiro', downloads: 'Mais descarregados', updated: 'Atualizados há pouco' },
    fits: 'Versão', fitsOptions: m => [['', `Só para a ${m}`], ['1', 'Qualquer versão']],
    install: 'Instalar', have: 'Instalado', pending: 'Começa no próximo reinício', pages: 'Páginas', previous: 'Anterior', next: 'Seguinte', pageOf: (a, b) => `Página ${a} de ${b}`,
    downloads: n => `${n} downloads`, by: a => `de ${a}`, noResults: 'Nenhum plugin encontrado. Tenta outras palavras ou qualquer versão.',
    siteFailed: s => `O ${s} não respondeu, por isso faltam os plugins de lá.`, updatedAgo: a => `atualizado ${a}`,
    willInstall: (v, a) => `Versão ${v}, publicada ${a}`, noneFits: (m, h) => `Nenhuma versão declara a ${m}.` + (h ? ` A mais recente que declara é a ${h}.` : ''),
    wasInstalled: (n, v) => `${n} ${v} foi instalado. Começa no próximo reinício.`, findMissing: n => `Procurar ${n}`,
    own: 'Pôr um plugin teu', ownFile: 'Ficheiro do plugin', ownPick: 'Escolher ficheiros', ownDrop: 'Ou arrasta ficheiros .jar para qualquer sítio desta página.', ownHelp: 'Um plugin que já tens é substituído, e a versão antiga fica guardada.',
    ownPage: 'Repositório do GitHub', ownPageHelp: 'Para um plugin com versões publicadas no GitHub, público ou privado. As atualizações passam a vir de lá. Um privado precisa de um token que o consiga ler, nas Definições.', privateRepo: 'Privado',
    dropHere: 'Larga os ficheiros .jar para os instalar', uploading: (n, a, b) => b > 1 ? `A enviar ${n} (${a} de ${b})…` : `A enviar ${n}…`, notJar: 'Só se podem instalar ficheiros .jar.', tooLarge: 'O ficheiro tem mais de 100 MB.', waitCheck: 'Espera que a verificação acabe.',
    took: r => r.same ? `O ${r.name} ${r.version} já está instalado.` : r.replaces ? `O ${r.name} passa da ${r.replaces} para a ${r.version} no próximo reinício.` : `O ${r.name} ${r.version} foi instalado. Começa no próximo reinício.`,
    followed: n => `O ${n} já estava instalado. As atualizações passam a vir deste repositório.`,
    links: { wiki: 'Documentação', issues: 'Comunicar um problema', discord: 'Discord' }, trust: 'Um plugin pode fazer tudo no servidor. Instala só os que são de confiança.',
    loading: 'A carregar…', progress: (a, b) => b ? `A verificar o plugin ${Math.min(a + 1, b)} de ${b}` : 'A verificar…', checkFailed: e => `A verificação falhou: ${translated(e)}`,
    restartNow: 'Reiniciar agora', restartAsk: 'Toda a gente é desligada e o servidor reinicia dentro de 10 segundos.',
    restartOff: 'O Pluginarr só consegue parar o servidor. Tem de haver algo que o volte a ligar, como o Docker com a regra de reinício “unless-stopped”. Sem isso, o servidor fica desligado.',
    restartAllow: 'Ele volta a ligar sozinho, ativar o botão', restartRow: 'Reiniciar a partir desta página e por MCP', on: 'Ligado', off: 'Desligado',
    goingDown: 'O servidor está a reiniciar', goingDownHelp: 'Esta página volta sozinha. Um servidor com muitos plugins demora um ou dois minutos.',
    stillDown: 'O servidor ainda não voltou. Vê se o contentor está ligado.', cameBack: 'O servidor voltou.',
    states: { disabled: 'Desligado por um erro ou por si próprio', not_loaded: 'Não foi carregado. Se o ficheiro é novo, reinicia o servidor.' },
    errors: n => n === 1 ? '1 erro desde o arranque' : `${n} erros desde o arranque`, errorsTitle: 'Erros desde que o servidor arrancou',
    otherErrors: 'Outros erros do servidor', otherHelp: 'O registo não diz de que plugin são.', times: n => `${n} vezes`, trace: 'Detalhes técnicos',
    noLog: 'Não deu para ler o registo do servidor, por isso só aparecem os plugins parados.',
    changes: { update: 'O que mudou', not_for_this_server: 'O que mudou, ainda não para este servidor', installed: 'Notas da versão instalada' },
    noNotes: 'Os autores não escreveram notas para esta versão.', noChanges: 'Não há notas para este plugin.', leftOut: n => `e mais ${n} versões anteriores`, whole: 'Ver na página',
    check: 'Verificar agora', checking: 'A verificar…', restart: 'Reiniciar servidor',
    checked: t => `Verificado ${t}`, never: 'A primeira verificação está a decorrer. Demora até um minuto.',
    newestBuild: 'build mais recente', newerBuild: n => `há a build ${n}`,
    waitingTitle: n => n === 1 ? '1 plugin muda no próximo reinício.' : `${n} plugins mudam no próximo reinício.`,
    upgradeTitle: 'Dá para subir a versão do Minecraft?',
    noNewer: v => `A ${v} é a versão mais recente do Paper.`,
    image: v => `Esta imagem Docker tem VERSION em ${v}, por isso qualquer reinício pode subir o servidor sozinho para a versão mais recente. Põe em VERSION a versão em que queres ficar.`,
    verdict: {
      ready: 'Sim. Todos os plugins declaram suporte.',
      ready_after_updates: 'Sim, depois de atualizar os plugins abaixo.',
      wait: 'É melhor esperar. Há plugins que ainda não declaram suporte.',
      check_unknown: 'Talvez. Testa primeiro os plugins que não deu para verificar.',
      server_not_stable: 'Ainda não. As builds do Paper para ela são menos estáveis do que as que aceitas.',
      needs_java: j => `Não com este Java. Precisa do Java ${j}.`,
      no_server_build: 'O Paper não tem nenhuma build.',
    },
    groups: { not_declared: 'Sem suporte declarado', after_update: 'Depois de atualizar', unknown: 'Não deu para verificar', ready: 'Prontos' },
    upTo: v => `até à ${v}`, show: 'Ver plugins', hide: 'Esconder plugins',
    plugins: 'Plugins', find: 'Pesquisar', anyValue: 'Todos', clear: 'Limpar filtros', found: (a, b) => a === b ? `${b} plugins` : `${a} de ${b} plugins`,
    filters: { state: 'Estado', code: 'Código', site: 'Site', channel: 'Aceita' },
    stateFilters: { updates: 'Com atualização', problems: 'Com erros', waiting: 'Mudam no próximo reinício', current: 'Atualizados', ignored: 'Atualizações ignoradas', lost: 'Página por confirmar' },
    sites: { modrinth: 'Modrinth', hangar: 'Hangar', github: 'GitHub', spigot: 'SpigotMC', none: 'Nenhum' },
    columns: { name: 'Plugin', version: 'Instalada', state: 'Estado', code: 'Código', license: 'Licença', site: 'Site', channel: 'Aceita', supports: 'Suporta até', published: 'Publicada', rule: 'Regra', errors: 'Erros', file: 'Ficheiro' },
    pickColumns: 'Colunas', resetColumns: 'Repor colunas', earlierColumn: c => `Pôr ${c} antes`, laterColumn: c => `Pôr ${c} depois`, sortBy: 'Ordenar por', ascending: 'Crescente', descending: 'Decrescente', actions: 'Ações',
    sourceAvailable: 'O código pode ser lido, mas a licença não deixa toda a gente usá-lo, mudá-lo e partilhá-lo. Por isso não conta como código aberto.',
    channel: 'Versões a aceitar', channels: { stable: 'Estável', beta: 'Beta', alpha: 'Alpha' }, channelGeneral: name => `Escolha geral (${name})`, channelNone: 'nenhuma para este servidor',
    channelAll: 'Para todos os plugins', channelPaper: 'O próprio Paper tem uma escolha à parte, junto da versão do servidor.',
    channelMeans: { stable: 'Só versões acabadas', beta: 'Estáveis e versões ainda em teste', alpha: 'Tudo, até versões de desenvolvimento' },
    channelHelp: 'As beta, e sobretudo as alpha, podem ter problemas graves. Com atualizações automáticas, também se instalam sozinhas.',
    channelOwn: n => n === 1 ? '1 plugin tem escolha própria.' : `${n} plugins têm escolha própria.`, channelEvery: 'Usar a escolha geral em todos', channelEveryDone: 'Todos os plugins seguem agora a escolha geral.',
    paperChannel: 'Versões do Paper a aceitar', paperChannelHelp: 'Decide que versões podes escolher aqui. A opção “Sempre a mais recente estável” fica só pelas estáveis.',
    fork: 'Fork', forkShow: 'Escolher um fork', forkHelp: 'Um fork é uma cópia do plugin alterada por outras pessoas. As atualizações passam a vir delas, por isso escolhe só um de confiança.',
    forkOf: s => `As atualizações vêm de um fork. O original é ${s}.`, forkBack: 'Voltar ao original', forkUse: 'Usar este fork', forkNone: 'Não foram encontrados forks no GitHub.',
    forkNoFile: 'sem versão para instalar', forkPage: 'Ou a página de outro fork', forkUsed: 'A versão do fork aparece agora como atualização.', forkLeft: 'As atualizações voltam a vir do original.', stars: n => n === 1 ? '1 estrela' : `${n} estrelas`,
    appearance: 'Aspeto', theme: 'Tema', themes: { '': 'Igual ao sistema', light: 'Claro', dark: 'Escuro' }, access: 'Acesso',
    githubLimit: at => `O GitHub não aceita mais pedidos até às ${at}. Até lá, os plugins que vêm de lá mostram o que já se sabia.`, githubToken: 'Token do GitHub', githubAdd: 'Pôr um token nas Definições',
    githubHelp: 'Sem token, o GitHub aceita 60 pedidos por hora do teu endereço. Com token, 5000. Para plugins públicos não precisa de permissões. Para instalar de um repositório privado, escolhe “Only select repositories”, seleciona-o e dá a “Contents” acesso só de leitura (Read-only).', githubMake: 'Criar um token no GitHub',
    githubHas: 'Há um token em uso.', githubSaved: 'O token ficou guardado.', githubGone: 'O token foi removido.', remove: 'Remover', noFile: v => `A ${v} não tem na página nenhum ficheiro para instalar. Se acabou de sair, o ficheiro pode demorar uns minutos, e esta página volta a ver sozinha.`,
    updateAll: 'Atualizar todos', update: 'Atualizar', get: 'Abrir página', cancel: 'Cancelar', details: 'Detalhes', close: 'Fechar',
    current: 'Atualizado', atRestart: v => `${v} no próximo reinício`, ignored: 'Atualizações ignoradas',
    notHere: (v, m) => `Há a ${v}, mas não declara a ${m}`, noSupport: m => `Não declara a ${m}`,
    open: { open: 'Código aberto', source_available: 'Código público, licença não aberta', closed: 'Código fechado', unknown: 'Não se sabe' },
    code: 'Código-fonte', page: 'Página do plugin', noPage: 'Página não encontrada', guess: t => `Talvez seja “${t}”. Está certo?`,
    yes: 'Sim, é esse', failed: e => `Não deu para verificar: ${translated(e)}`,
    rule: 'Atualizações', rules: { default: 'Seguir a regra geral', auto: 'Instalar automaticamente', notify: 'Só avisar', ignore: 'Ignorar' },
    source: 'Página no Modrinth, Hangar, GitHub ou SpigotMC', save: 'Guardar', search: 'Procurar outra vez',
    earlier: 'Versão anterior', back: 'Voltar a esta',
    settings: 'Definições', general: 'Regra geral das atualizações',
    generalHelp: 'As atualizações automáticas só usam páginas confirmadas e versões que declaram a tua versão do Minecraft. São aplicadas no próximo reinício.',
    mcp: 'Endereço do servidor MCP', mcpHelp: 'Adiciona este endereço como conector no Claude ou noutro cliente MCP e entra com a palavra-passe desta página.',
    key: 'Chave para clientes que não conseguem iniciar sessão', newKey: 'Criar chave', replaceKey: 'Substituir a chave',
    keyOnce: 'Copia-a agora. Não volta a aparecer. Envia-a como “Authorization: Bearer …”.', copy: 'Copiar', copied: 'Copiado.',
    pass: 'Mudar a palavra-passe', passNow: 'Palavra-passe atual', passNew: 'Palavra-passe nova (pelo menos 12 caracteres)', passAgain: 'Repete a palavra-passe nova',
    passHelp: 'As outras sessões terminam, e os clientes MCP, como o Claude, têm de se ligar outra vez.', passSave: 'Mudar palavra-passe',
    passDone: 'A palavra-passe foi mudada.', passDiffer: 'As duas palavras-passe novas são diferentes.',
    problems: { wrong_current: 'A palavra-passe atual não está certa.', password_length: 'A palavra-passe nova precisa de 12 a 200 caracteres.', too_many: 'Demasiadas tentativas. Espera 15 minutos.' },
    language: 'Idioma', leave: 'Sair', offline: 'O servidor não respondeu. Tenta outra vez.',
    done: (n, v) => `${n} ${v} foi descarregado.`, notDone: (n, p) => `${n}: ${translated(p)}`, nothing: 'Não há nada aqui.',
    none: 'Não havia nada para atualizar.',
  },
};

/** What the server says in English, in Portuguese. Anything else is shown as it came. */
const PORTUGUESE = [
  [/^There is no update for it\.$/, () => 'Não há atualização.'],
  [/^Its page was only guessed from the name\. Confirm the page first\.$/, () => 'A página foi só um palpite pelo nome. Confirma primeiro a página.'],
  [/^It has to be downloaded by hand: (.*)$/, page => `Tem de ser descarregado à mão: ${page}`],
  [/^It also needs: (.*)$/, names => `Também precisa de: ${names}`],
  [/^(.*) is already installed, as part of (.*)$/, (name, other) => `${name} já está instalado, como parte de ${other}`],
  [/^(.*) is already installed$/, name => `${name} já está instalado`],
  [/^This version needs Minecraft (.*)$/, version => `Esta versão precisa do Minecraft ${version}`],
  [/^This version needs Java (\d+) and the server runs Java (\d+)$/, (a, b) => `Esta versão precisa do Java ${a} e o servidor tem o Java ${b}`],
  [/^Minecraft (.*) needs Java (\d+) and the server runs Java (\d+)\.?$/, (v, a, b) => `O Minecraft ${v} precisa do Java ${a} e o servidor tem o Java ${b}.`],
  [/^The download answered (\d+)$/, code => `O descarregamento respondeu ${code}`],
  [/^The download is larger than 200 MB$/, () => 'O ficheiro tem mais de 200 MB'],
  [/^The downloaded file is not a plugin$/, () => 'O ficheiro descarregado não é um plugin'],
  [/^The downloaded file is not the one the site published$/, () => 'O ficheiro descarregado não é o que o site publicou'],
  [/^The downloaded file is not the plugin (.*), but (.*)$/, (a, b) => `O ficheiro descarregado não é o plugin ${a}, é o ${b}`],
  [/^The downloaded file is not the plugin (.*)$/, name => `O ficheiro descarregado não é o plugin ${name}`],
  [/^There is no such (?:earlier version|backup) of (.*?)\.?$/, name => `Essa versão anterior de ${name} não existe.`],
  [/^Nothing is waiting for (.*)\.$/, name => `Não há nada à espera em ${name}.`],
  [/^No plugin is called (.*)\.$/, name => `Nenhum plugin se chama ${name}.`],
  [/^The first check has not finished yet\.$/, () => 'A primeira verificação ainda não acabou.'],
  [/^No version of (.*) can be installed on Minecraft (.*)\.$/, (name, version) => `Nenhuma versão de ${name} pode ser instalada no Minecraft ${version}.`],
  [/^Only plugins on Modrinth and Hangar can be installed from here\.$/, () => 'Daqui só se podem instalar plugins do Modrinth e do Hangar.'],
  [/^Give the plugin's page on Modrinth, Hangar, GitHub or SpigotMC\.$/, () => 'Escreve a página do plugin no Modrinth, Hangar, GitHub ou SpigotMC.'],
  [/^GitHub shows no such repository\. If it is private, the token/, () => 'O GitHub não mostra esse repositório. Se é privado, o token das Definições precisa de ter acesso a ele.'],
  [/^GitHub shows no such repository\. If it is private, add/, () => 'O GitHub não mostra esse repositório. Se é privado, põe primeiro um token nas Definições.'],
  [/^(.*) has no release with one \.jar file to install\.$/, name => `O ${name} não tem nenhuma versão publicada com um ficheiro .jar para instalar.`],
  [/^The GitHub token needs read-only access to the contents of this repository$/, () => 'O token do GitHub precisa de acesso de leitura a “Contents” neste repositório'],
  [/^GitHub did not say where the file is$/, () => 'O GitHub não disse onde está o ficheiro'],
  [/^That file is not a plugin for this server\.$/, () => 'Esse ficheiro não é um plugin para este servidor.'],
  [/^The file is larger than 100 MB\.$/, () => 'O ficheiro tem mais de 100 MB.'],
  [/^That page does not exist\.$/, () => 'Essa página não existe.'],
  [/^The page of (.*) is not known for certain, so its notes are not shown\.$/, name => `A página de ${name} não está confirmada, por isso as notas não aparecem.`],
  [/^The code of (.*) is not on GitHub, so its forks are not known\.$/, name => `O código de ${name} não está no GitHub, por isso não se conhecem forks.`],
  [/^That fork has no version that can be installed from here\.$/, () => 'Esse fork não tem nenhuma versão que se possa instalar daqui.'],
  [/^That is the page of the original\.$/, () => 'Essa é a página do original.'],
  [/^The worlds are already on (.*) and cannot go back to an older version\.$/, version => `Os mundos já estão na ${version} e não podem voltar a uma versão mais antiga.`],
  [/^Paper has no build for Minecraft (.*)\.$/, version => `O Paper não tem nenhuma build para o Minecraft ${version}.`],
  [/^Paper (.*) has no build (.*)\.$/, (version, build) => `O Paper ${version} não tem a build ${build}.`],
  [/^GitHub allows no more requests this hour$/, () => 'O GitHub não aceita mais pedidos nesta hora'],
  [/^GitHub does not accept (?:the|that) token\.?$/, () => 'O GitHub não aceita esse token.'],
  [/^That does not look like a GitHub token\.$/, () => 'Isso não parece ser um token do GitHub.'],
  [/^Restarting from here is switched off\./, () => 'Reiniciar a partir daqui está desligado. Liga-se nas Definições.'],
  [/^(\S+\.\S+) answered 403$/, site => `${site} recusou o pedido, talvez por serem muitos seguidos. Tenta daqui a uma hora.`],
  [/^(\S+\.\S+) answered (\d+)$/, (site, code) => `${site} respondeu ${code}`],
  [/^(\S+\.\S+) gave an unreadable answer$/, site => `${site} deu uma resposta que não se consegue ler`],
  [/^The request could not be read\.$/, () => 'Não deu para ler o pedido.'],
];

function translated(text) {
  if (language !== 'pt') return text;
  for (const [pattern, words] of PORTUGUESE) {
    const found = String(text).match(pattern);
    if (found) return words(...found.slice(1));
  }
  return text;
}

const app = document.getElementById('app');
const notice = document.getElementById('notice');
let language = localStorage.getItem('language') || (navigator.language.startsWith('pt') ? 'pt' : 'en');
let t = WORDS[language];
let data = null;
/** Which action is running, such as "update:ViaVersion", or null. */
let busy = null;
let asking = false;
let requests = 0;
let key = null;
let noticeTimer;
let passwords = null;
let drawnCheck = null;
let view = viewOf(location.hash);
const opened = new Set();
const details = new Map();
/** Notes and errors that were loaded. Their elements are kept, so that what is unfolded stays so. */
const panels = new Map();

function viewOf(hash) {
  const name = hash.slice(1);
  return ['discover', 'settings'].includes(name) ? name : 'mine';
}

/** Everything that was made in the other language is made again. */
function speak(value) {
  language = value;
  localStorage.setItem('language', value);
  t = WORDS[value];
  passwords = null;
  panels.clear();
  discover.node = null;
  dialog.close();
  document.documentElement.lang = language;
  data ? draw() : signIn();
}

function languages(id, short = false) {
  return el('select.languages', { id, 'aria-label': t.language, onchange: event => speak(event.target.value) },
    [['pt', 'Português'], ['en', 'English']].map(([value, text]) =>
      el('option', { value, selected: value === language, lang: value }, short ? value.toUpperCase() : text)));
}

/** Makes an element. Text always goes in as text, never as HTML, because most of it comes from other sites. */
function el(tag, props = {}, ...children) {
  const [name, ...classes] = tag.split('.');
  const node = document.createElement(name);
  if (classes.length) node.className = classes.join(' ');
  for (const [prop, value] of Object.entries(props)) {
    if (prop.startsWith('on')) node.addEventListener(prop.slice(2), value);
    else if (prop in node && prop !== 'list') node[prop] = value;
    else node.setAttribute(prop, value);
  }
  node.append(...children.flat().filter(child => child !== null && child !== undefined && child !== false));
  return node;
}

function link(url, text) {
  return url && url.startsWith('https://') ? el('a', { href: url, target: '_blank', rel: 'noopener noreferrer' }, text) : null;
}

function locked() {
  return busy !== null || data.checking;
}

/** With an id, the button shows that its own action is running. */
function button(text, action, kind = '', id = '') {
  const running = id !== '' && busy === id;
  return el('button' + kind + (running ? '.busy' : ''), { type: 'button', disabled: locked(), 'aria-busy': String(running), onclick: action }, text);
}

function spinner(text) {
  return el('p.loading', { role: 'status' }, text);
}

function say(text) {
  notice.textContent = text;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => { notice.textContent = ''; }, 8000);
}

/** Quiet requests are the ones nobody asked for. The others show a line at the top while they run. */
async function ask(action, body, quiet) {
  if (quiet) return request(action, body);
  document.body.classList.toggle('working', ++requests > 0);
  try {
    return await request(action, body);
  } finally {
    document.body.classList.toggle('working', --requests > 0);
  }
}

async function request(action, body) {
  const file = body instanceof Blob;
  const response = await fetch('/api/' + action, body === undefined ? {} : {
    method: 'POST', headers: { 'Content-Type': file ? 'application/octet-stream' : 'application/json', 'X-Pluginarr': '1' }, body: file ? body : JSON.stringify(body),
  });
  const answer = await response.json();
  if (response.status === 401) throw Object.assign(new Error(answer.problem), { signedOut: true });
  if (!response.ok) throw new Error(answer.problem);
  return answer;
}

function trouble(error) {
  if (error.signedOut) {
    data = null;
    signIn();
  } else {
    say(error instanceof TypeError || error instanceof SyntaxError ? t.offline : t.problems[error.message] || translated(error.message));
  }
}

async function act(action, body, id = action) {
  if (busy) return null;
  busy = id;
  draw();
  try {
    data = await ask(action, body);
    details.clear();
    return data;
  } catch (error) {
    trouble(error);
    return null;
  } finally {
    busy = null;
    if (data) draw();
  }
}

async function update(body) {
  const answer = await act('update', body, 'update:' + (body.names || ''));
  if (!answer) return;
  say(answer.results.map(r => r.downloaded ? t.done(r.name, r.version) : t.notDone(r.name, r.problem)).join(' ') || t.none);
}

function signIn() {
  document.documentElement.lang = language;
  dialog.close();
  const input = el('input', { type: 'password', id: 'password', autocomplete: 'current-password', required: true });
  const wrong = el('p.wrong', { role: 'alert' });
  app.replaceChildren(el('main.gate', {},
    el('h1', {}, 'Pluginarr'),
    el('form', {
      onsubmit: async event => {
        event.preventDefault();
        const enter = event.target.querySelector('button');
        enter.disabled = true;
        enter.classList.add('busy');
        try {
          await ask('login', { password: input.value });
          await load();
        } catch (error) {
          wrong.textContent = error.signedOut ? t.wrong : t.problems[error.message] || t.offline;
          input.select();
        } finally {
          enter.disabled = false;
          enter.classList.remove('busy');
        }
      },
    }, el('label', { htmlFor: 'password' }, t.password), input, wrong, el('button.main', {}, t.enter)),
    el('p.soft', {}, t.forgot, ' ', el('code', {}, 'pluginarr password')), languages('gate-language')));
  input.focus();
}

async function load(quiet) {
  try {
    data = await ask('overview', undefined, quiet);
    draw();
  } catch (error) {
    if (data && !error.signedOut) return;
    trouble(error);
    if (!error.signedOut) signIn();
  }
}

function ago(time) {
  const minutes = Math.round((Date.now() - new Date(time)) / 60000);
  const format = new Intl.RelativeTimeFormat(language, { numeric: 'auto' });
  if (minutes < 60) return format.format(-minutes, 'minute');
  return minutes < 2880 ? format.format(-Math.round(minutes / 60), 'hour') : format.format(-Math.round(minutes / 1440), 'day');
}

function header() {
  const server = data.server;
  const build = !server.newest_build ? '' : server.newest_build > server.build ? ` (${t.newerBuild(server.newest_build)})`
    : ` (${t.newestBuild})`;
  const checking = busy === 'check' || data.checking;
  return el('header.top', {},
    el('img', { src: '/icon.svg', alt: '' }),
    el('div.server', {}, el('h1', {}, 'Pluginarr'),
      el('p', {}, `${server.software} ${server.minecraft}, build ${server.build}${build}, Java ${server.java}. `,
        data.checked ? t.checked(ago(data.checked)) + '.' : '')),
    button(t.restart, () => { asking = !asking; draw(); }),
    el('button' + (checking ? '.busy' : ''), { type: 'button', disabled: locked(), onclick: () => act('check', {}) }, checking ? t.checking : t.check));
}

function progress() {
  return el('div.progress', { id: 'progress' }, el('p', { role: 'status' }, t.progress(data.looked, data.to_look)),
    el('progress', data.to_look ? { max: data.to_look, value: data.looked } : {}));
}

function restartPanel() {
  const allowed = data.can_restart;
  return el('div.asking', { role: 'alertdialog', 'aria-label': t.restart },
    el('p', {}, allowed ? t.restartAsk : t.restartOff),
    allowed && data.server.next && data.server.next.changes && el('p', {}, t.atNext(data.server.next.minecraft, data.server.next.build)),
    allowed && movesByItself() && el('p.soft', {}, data.server.next ? t.atLatest : t.image(data.server.image_version)),
    el('div.row', {},
      allowed ? button(t.restartNow, async () => {
        const started = data.started;
        if (await act('restart', {})) { asking = false; waitForServer(started); }
      }, '.main', 'restart') : button(t.restartAllow, () => act('allow-restart', { allowed: true }), '', 'allow-restart'),
      button(t.cancel, () => { asking = false; draw(); }, '.plain')));
}

/** Covers the page until the server that answers is a newly started one. */
async function waitForServer(started) {
  data = null;
  const late = el('p.wrong', { role: 'alert' });
  app.replaceChildren(el('main.gate', {}, el('h1', {}, t.goingDown), spinner(t.loading), el('p.soft', {}, t.goingDownHelp), late));
  const began = Date.now();
  while (true) {
    await new Promise(done => setTimeout(done, 3000));
    if (Date.now() - began > 300000) late.textContent = t.stillDown;
    try {
      const fresh = await ask('overview', undefined, true);
      if (fresh.started !== started) {
        data = fresh;
        panels.clear();
        draw();
        say(t.cameBack);
        return;
      }
    } catch (error) {
      if (error.signedOut) { trouble(error); return; }
    }
  }
}

function movesByItself() {
  return /^(latest|snapshot)$/i.test(data.server.image_version || '');
}

const CHANNELS = ['stable', 'beta', 'alpha'];
const takes = (channel, other) => CHANNELS.indexOf(other) <= CHANNELS.indexOf(channel);

/** Beta is orange and alpha is red everywhere. Stable is what people expect, so it has no mark. */
function mark(channel) {
  return CHANNELS.indexOf(channel) > 0 && el('span.tag.' + channel, {}, t.channels[channel]);
}

/** The channel of a Paper build, from the name that PaperMC gives it. */
function level(channel) {
  return !channel || ['STABLE', 'RECOMMENDED'].includes(channel) ? 'stable' : channel === 'ALPHA' ? 'alpha' : 'beta';
}

/** @param notes what to say under each channel; general, when given, is the channel that applies without an own choice */
function channelPicker(id, title, value, notes, change, general) {
  const options = CHANNELS.map(channel => [channel, t.channels[channel], notes[channel], channel]);
  if (general) options.unshift(['default', t.channelGeneral(t.channels[general]), null, general]);
  return el('fieldset.channels', { disabled: locked() }, el('legend', {}, title), options.map(([option, text, note, tone]) =>
    el('label.' + tone, {}, el('input', { type: 'radio', name: id, id: `${id}-${option}`, value: option, checked: option === value, onchange: () => change(option) }),
      el('span', {}, el('strong', {}, text), note && el('small', {}, note)))));
}

/** The newest Minecraft version whose newest Paper build is in each channel. */
function paperNotes() {
  const server = data.server;
  const known = [...server.newer_versions.map(version => [level(version.paper_channel), version.minecraft, version.paper_build]),
    [level(server.newest_build_channel), server.minecraft, server.newest_build]].filter(([, , build]) => build);
  return Object.fromEntries(CHANNELS.map(channel => {
    const found = known.find(([of]) => of === channel);
    return [channel, found ? `${found[1]}, build ${found[2]}` : '—'];
  }));
}

function upgrades() {
  const server = data.server;
  const image = !server.next && movesByItself()
    && el('p.soft', {}, t.image(server.image_version));
  const versions = server.newer_versions.map(version => {
    const verdict = t.verdict[version.verdict];
    const known = details.get(version.minecraft);
    return el('div.version', {}, el('strong.mono', {}, version.minecraft, mark(level(version.paper_channel))),
      el('p', {}, typeof verdict === 'function' ? verdict(version.java_needed) : verdict),
      button(known ? t.hide : t.show, async () => {
        if (known) details.delete(version.minecraft);
        else {
          try {
            details.set(version.minecraft, await ask('upgrade?minecraft=' + encodeURIComponent(version.minecraft)));
          } catch (error) {
            trouble(error);
            return;
          }
        }
        draw();
      }, '.plain'),
      known && el('div.groups', {}, Object.keys(t.groups).filter(group => known[group].length).map(group =>
        el('p', {}, el('strong', {}, `${t.groups[group]}: `), known[group].map(plugin => plugin.name
          + (group === 'not_declared' && plugin.highest_declared ? ` (${t.upTo(plugin.highest_declared)})` : '')).join(', ')))));
  });
  return el('section', {}, el('h2', {}, t.upgradeTitle), el('div.sheet', {},
    el('div', {}, channelPicker('paper', t.paperChannel, server.accepts, paperNotes(), channel => act('server-channel', { channel })),
      server.next && el('p.soft', {}, t.paperChannelHelp)),
    server.error ? el('p.wrong', {}, t.failed(server.error)) : versions.length ? versions : el('p', {}, t.noNewer(server.minecraft)),
    image, server.image_version && !server.next && el('p.soft', {}, t.noControl), server.next && serverChoice()));
}

const choice = { node: null, minecraft: null, build: '', builds: new Map(), backup: false, for: '' };

/** The choice is kept while the page is drawn again, and starts over when the saved one changes. */
function serverChoice() {
  const next = data.server.next;
  const saved = JSON.stringify([next, data.server.minecraft, language]);
  if (choice.for !== saved) Object.assign(choice, { for: saved, minecraft: next.minecraft, build: next.build ? String(next.build) : '', backup: false });
  choice.node = choice.node || el('div.choice');
  drawChoice();
  return choice.node;
}

async function loadBuilds(minecraft) {
  choice.builds.set(minecraft, null);
  try {
    choice.builds.set(minecraft, (await ask('builds?minecraft=' + encodeURIComponent(minecraft))).builds);
  } catch (error) {
    choice.builds.delete(minecraft);
    trouble(error);
    return;
  }
  if (data && choice.minecraft === minecraft) drawChoice();
}

function drawChoice() {
  const server = data.server;
  const next = server.next;
  const latest = choice.minecraft === 'latest';
  if (!latest && !choice.builds.has(choice.minecraft)) loadBuilds(choice.minecraft);
  const builds = choice.builds.get(choice.minecraft) || [];
  const newer = server.newer_versions.find(version => version.minecraft === choice.minecraft);
  const moving = !latest && choice.minecraft !== server.minecraft;
  const picked = choice.build ? builds.find(build => String(build.build) === choice.build) : builds[0];
  const grade = picked ? level(picked.channel) : 'stable';
  const changed = choice.minecraft !== next.minecraft || choice.build !== (next.build ? String(next.build) : '');
  const verdict = newer && t.verdict[newer.verdict];
  const graded = channel => channel === 'stable' ? '' : ` (${t.channels[channel]})`;
  const versions = [['latest', t.alwaysLatest], [server.minecraft, `${server.minecraft} (${t.running})`],
    ...[...server.newer_versions].reverse()
      .filter(version => version.paper_build && takes(server.accepts, level(version.paper_channel)) || version.minecraft === choice.minecraft)
      .map(version => [version.minecraft, version.minecraft + graded(level(version.paper_channel))])];
  if (!versions.some(([value]) => value === choice.minecraft)) versions.push([choice.minecraft, choice.minecraft]);
  const options = [['', t.newestOf + (builds.length ? ` (${builds[0].build})` + graded(level(builds[0].channel)) : '')], ...builds.filter(build =>
    takes(server.accepts, level(build.channel)) || String(build.build) === choice.build).map(build =>
    [String(build.build), `${build.build}, ${ago(build.published)}` + graded(level(build.channel)) + (moving || build.build !== server.build ? '' : ` (${t.running})`)])];
  if (choice.build && !builds.some(build => String(build.build) === choice.build)) options.push([choice.build, choice.build]);
  const focused = document.activeElement && document.activeElement.id;
  choice.node.replaceChildren(...[
    el('h3', {}, t.choose), el('p.soft', {}, t.chooseHelp),
    el('div.row', {},
      el('div', {}, el('label', { htmlFor: 'minecraft' }, t.minecraft), choose('minecraft', versions, choice.minecraft, value => {
        Object.assign(choice, { minecraft: value, build: '', backup: false });
        drawChoice();
      })),
      !latest && el('div', {}, el('label', { htmlFor: 'build' }, t.build), choose('build', options, choice.build, value => { choice.build = value; drawChoice(); })),
      changed && el('button.main' + (busy === 'server' ? '.busy' : ''), { type: 'button', disabled: locked() || moving && !choice.backup, onclick: async () => {
        if (await act('server', { minecraft: choice.minecraft, build: choice.build })) say(t.chosen);
      } }, t.keepChoice)),
    latest && el('p', {}, t.atLatest),
    moving && el('p.wrong', {}, t.oneWay(choice.minecraft)),
    moving && verdict && newer.verdict !== 'server_not_stable' && el('p', {}, typeof verdict === 'function' ? verdict(newer.java_needed) : verdict),
    grade !== 'stable' && el('p.' + grade, {}, mark(grade), ' ', t.unstableHelp),
    moving && changed && el('label.check', {}, el('input', { type: 'checkbox', id: 'backup', checked: choice.backup,
      onchange: event => { choice.backup = event.target.checked; drawChoice(); } }), t.haveBackup),
    !latest && !choice.builds.get(choice.minecraft) && spinner(t.loading),
    builds.length > 0 && el('details', { open: choice.open || false, ontoggle: event => { choice.open = event.target.open; } }, el('summary', {}, t.whatChanged),
      el('ul.builds', {}, builds.slice(0, 15).map(build => el('li', {}, el('strong.mono', {}, String(build.build)), mark(level(build.channel)), ' ', build.changes.join('; '))))),
  ].filter(Boolean));
  if (focused && ['minecraft', 'build', 'backup'].includes(focused)) document.getElementById(focused)?.focus();
}

const FILTERS = {
  updates: plugin => plugin.policy !== 'ignore' && !plugin.waiting && plugin.update,
  problems: plugin => troubled(plugin),
  waiting: plugin => plugin.waiting,
  current: plugin => plugin.confirmed && !plugin.update && !plugin.waiting,
  ignored: plugin => plugin.policy === 'ignore',
  lost: plugin => !plugin.confirmed,
};

function troubled(plugin) {
  return !['running', 'new'].includes(plugin.state) || plugin.error_count > 0;
}

function site(plugin) {
  return plugin.confirmed && plugin.source ? plugin.source.split(':')[0] : 'none';
}

/** What needs someone comes first when the table is sorted by state. */
function urgency(plugin) {
  return [troubled(plugin), FILTERS.updates(plugin), plugin.waiting, plugin.not_for_this_server, plugin.page && !plugin.confirmed,
    !plugin.page, plugin.policy !== 'ignore'].findIndex(Boolean) + 1 || 9;
}

function state(plugin) {
  if (plugin.waiting) return el('span.held', {}, t.atRestart(plugin.waiting));
  if (!plugin.page) return el('span.soft', {}, t.noPage);
  if (plugin.policy === 'ignore') return el('span.soft', {}, t.ignored);
  if (plugin.update) return el('span.next.mono.' + plugin.update.channel, {}, plugin.update.version, mark(plugin.update.channel));
  if (!plugin.confirmed) return el('span.soft', {}, t.guess(plugin.page_title));
  return el('span', {}, t.current);
}

function stateCell(plugin) {
  const minecraft = data.server.minecraft;
  const note = plugin.not_for_this_server ? t.notHere(plugin.not_for_this_server.version, minecraft)
    : plugin.supports_server === 'not_declared' ? t.noSupport(minecraft) : null;
  return [state(plugin), note && el('small', {}, note),
    plugin.update && plugin.update.file_missing && !plugin.waiting && el('small', {}, t.noFile(plugin.update.version)),
    t.states[plugin.state] && el('small.wrong', {}, t.states[plugin.state]),
    plugin.error_count > 0 && el('small.wrong', {}, t.errors(plugin.error_count))];
}

const words = (a, b) => String(a ?? '').localeCompare(String(b ?? ''), language, { numeric: true, sensitivity: 'base' });

/** How each column looks, and what it is sorted by. Empty values always come last. */
const COLUMNS = {
  name: { show: plugin => el('strong', {}, plugin.name), value: plugin => plugin.name },
  version: { show: plugin => el('span.mono', {}, plugin.version, mark(plugin.installed_channel)), value: plugin => plugin.version },
  state: { show: stateCell, value: urgency },
  code: { show: plugin => t.open[plugin.open_source], value: plugin => ['open', 'source_available', 'closed', 'unknown'].indexOf(plugin.open_source) },
  license: { show: plugin => plugin.confirmed && plugin.license, value: plugin => plugin.confirmed ? plugin.license : null },
  site: { show: plugin => [plugin.confirmed && link(plugin.page, t.sites[site(plugin)]) || t.sites[site(plugin)], plugin.fork_of && el('span.tag', {}, t.fork), plugin.private_repository && el('span.tag', {}, t.privateRepo)], value: plugin => site(plugin) === 'none' ? null : site(plugin) },
  channel: { show: plugin => mark(plugin.channel) || t.channels[plugin.channel], value: plugin => CHANNELS.indexOf(plugin.channel) },
  supports: { show: plugin => plugin.highest_minecraft && el('span.mono', {}, plugin.highest_minecraft), value: plugin => plugin.highest_minecraft },
  published: { show: plugin => plugin.installed_published && ago(plugin.installed_published), value: plugin => plugin.installed_published },
  rule: { show: plugin => t.rules[plugin.policy], value: plugin => t.rules[plugin.policy] },
  errors: { show: plugin => plugin.error_count || null, value: plugin => plugin.error_count },
  file: { show: plugin => el('span.mono', {}, plugin.file), value: plugin => plugin.file },
};
const FIRST_COLUMNS = { order: Object.keys(COLUMNS), shown: ['name', 'version', 'state', 'code', 'site'], sort: 'state', down: false };

/** How someone likes the table stays in their browser. */
const table = { text: '', state: '', code: '', site: '', channel: '', picking: false, ...readTable() };

function readTable() {
  let saved = {};
  try { saved = JSON.parse(localStorage.getItem('table')) || {}; } catch (broken) { /* Starts over. */ }
  const known = list => Array.isArray(list) ? list.filter((name, i) => COLUMNS[name] && list.indexOf(name) === i) : [];
  const order = known(saved.order);
  return {
    order: [...order, ...FIRST_COLUMNS.order.filter(name => !order.includes(name))],
    shown: known(saved.shown).length ? [...new Set(['name', ...known(saved.shown)])] : FIRST_COLUMNS.shown,
    sort: COLUMNS[saved.sort] ? saved.sort : FIRST_COLUMNS.sort, down: saved.down === true,
  };
}

function setTable(change) {
  Object.assign(table, change);
  const { order, shown, sort, down } = table;
  localStorage.setItem('table', JSON.stringify({ order, shown, sort, down }));
  draw();
}

function sortBy(name) {
  setTable({ sort: name, down: table.sort === name && !table.down });
}

function sorted(list) {
  const value = COLUMNS[table.sort].value;
  const empty = plugin => value(plugin) === null || value(plugin) === undefined || value(plugin) === '';
  return [...list].sort((a, b) => empty(a) - empty(b) || (table.down ? -1 : 1) * words(value(a), value(b)) || words(a.name, b.name));
}

const TESTS = {
  text: (plugin, text) => [plugin.name, plugin.description, plugin.page_title, plugin.license].some(part => part && part.toLowerCase().includes(text.trim().toLowerCase())),
  state: (plugin, name) => Boolean(FILTERS[name](plugin)),
  code: (plugin, name) => plugin.open_source === name,
  site: (plugin, name) => site(plugin) === name,
  channel: (plugin, name) => plugin.channel === name,
};

/** The plugins that pass the filters, leaving one filter out to count what it would give. */
function matching(without) {
  return data.plugins.filter(plugin => Object.entries(TESTS).every(([name, test]) => name === without || !table[name] || test(plugin, table[name])));
}

function tableFilter(name, options) {
  const rest = matching(name);
  return el('div', {}, el('label', { htmlFor: 'table-' + name }, t.filters[name]),
    el('select', { id: 'table-' + name, onchange: event => { table[name] = event.target.value; draw(); } },
      el('option', { value: '', selected: !table[name] }, t.anyValue),
      Object.entries(options).map(([value, text]) => [value, text, rest.filter(plugin => TESTS[name](plugin, value)).length])
        .filter(([value, , count]) => count || value === table[name])
        .map(([value, text, count]) => el('option', { value, selected: value === table[name] }, `${text} (${count})`))));
}

function columnPicker() {
  const move = (name, by) => {
    const order = [...table.order];
    const from = order.indexOf(name);
    order.splice(from, 1);
    order.splice(from + by, 0, name);
    setTable({ order });
  };
  return el('div.columns', { id: 'columns' }, el('ul', {}, table.order.map((name, i) => el('li', {},
    el('label.check', {}, el('input', { type: 'checkbox', id: 'column-' + name, checked: table.shown.includes(name), disabled: name === 'name',
      onchange: event => setTable({ shown: event.target.checked ? [...table.shown, name] : table.shown.filter(other => other !== name) }) }), t.columns[name]),
    el('button.plain', { type: 'button', id: 'earlier-' + name, disabled: i === 0, 'aria-label': t.earlierColumn(t.columns[name]), onclick: () => move(name, -1) }, '↑'),
    el('button.plain', { type: 'button', id: 'later-' + name, disabled: i === table.order.length - 1, 'aria-label': t.laterColumn(t.columns[name]), onclick: () => move(name, 1) }, '↓')))),
  el('button', { type: 'button', onclick: () => setTable(FIRST_COLUMNS) }, t.resetColumns));
}

function pluginRows(plugin, columns) {
  const open = opened.has(plugin.name);
  const action = plugin.waiting ? button(t.cancel, () => act('cancel', { name: plugin.name }, 'cancel:' + plugin.name), '', 'cancel:' + plugin.name)
    : !plugin.update || plugin.policy === 'ignore' ? null
      : plugin.update.installable ? button(t.update, () => update({ names: [plugin.name] }), '.main', 'update:' + plugin.name)
        : plugin.confirmed && link(plugin.update.page, t.get);
  return [el('tr' + (open ? '.open' : ''), {},
    columns.map(name => el(name === 'name' ? 'th' : 'td', name === 'name' ? { scope: 'row' } : { 'data-label': t.columns[name] },
      [COLUMNS[name].show(plugin)].flat().filter(part => part || part === 0))),
    el('td.act', {}, el('div', {}, action, el('button.plain', {
      type: 'button', 'aria-expanded': String(open), 'aria-label': `${open ? t.close : t.details}: ${plugin.name}`,
      onclick: () => { open ? opened.delete(plugin.name) : opened.add(plugin.name); draw(); },
    }, open ? t.close : t.details)))),
  open && el('tr.details', {}, el('td', { colSpan: columns.length + 1 }, more(plugin)))];
}

function choose(id, options, value, change) {
  return el('select', { id, disabled: locked(), onchange: event => change(event.target.value) },
    options.map(([option, text]) => el('option', { value: option, selected: option === value }, text)));
}

/** Loads something once and shows it in an element that is used again each time the page is drawn. */
function panel(key, address, show) {
  if (!panels.has(key)) {
    const node = el('div.panel', {}, spinner(t.loading));
    panels.set(key, node);
    ask(address, undefined, true).then(answer => node.replaceChildren(...[show(answer)].flat().filter(Boolean)), error => {
      panels.delete(key);
      if (error.signedOut) trouble(error);
      else node.replaceChildren(el('p.wrong', {}, error instanceof TypeError || error instanceof SyntaxError ? t.offline : t.failed(error.message)));
    });
  }
  return panels.get(key);
}

function errorsPanel(name, count) {
  return panel(`errors:${name}:${count}`, 'errors?name=' + encodeURIComponent(name), answer => [
    el('h3', {}, t.errorsTitle),
    answer.errors.map(error => el('div.error', {}, el('p.mono', {}, error.message),
      el('p.soft', {}, ago(error.last), error.count > 1 && ', ' + t.times(error.count)),
      error.detail && el('details', {}, el('summary', {}, t.trace), el('pre', { tabIndex: 0 }, error.detail))))].flat());
}

function changesPanel(plugin) {
  return panel(`changes:${plugin.name}:${plugin.channel}`, 'changes?name=' + encodeURIComponent(plugin.name), answer => [
    el('h3', {}, t.changes[answer.about]),
    answer.versions.length ? answer.versions.map((version, index) => el('details.version-notes', { open: index === 0 },
      el('summary', {}, el('strong.mono', {}, version.version, mark(version.channel)), ' ', el('span.soft', {}, ago(version.published))),
      el('div.notes', {}, version.notes.trim() ? markdown(version.notes) : el('p.soft', {}, t.noNotes), link(version.page, t.whole)))) : el('p.soft', {}, t.noChanges),
    answer.left_out > 0 && el('p.soft', {}, t.leftOut(answer.left_out))].flat());
}

const TAGS = /<\/?(?:a|abbr|b|big|blockquote|center|code|details|div|em|figure|font|h[1-6]|hr|i|iframe|kbd|li|ol|p|picture|pre|s|section|small|source|span|strong|sub|summary|sup|table|tbody|td|th|thead|tr|u|ul|video)\b[^<>]*>/gi;

/** Turns the HTML that authors mix into Markdown into Markdown, and drops the rest of it. */
function fromHtml(source) {
  return source.replace(/<!--[^]*?-->/g, '').replace(/<(script|style)\b[^]*?<\/\1>/gi, '')
    .replace(/<\/?br\s*\/?>/gi, '\n')
    .replace(/<img\b[^<>]*?\bsrc\s*=\s*["']?([^"'\s<>]+)[^<>]*>/gi, '![]($1)')
    .replace(/<a\b[^<>]*?\bhref\s*=\s*["']?(https:[^"'\s<>]+)[^<>]*>([^<>]*)<\/a>/gi, '[$2]($1)')
    .replace(/<(b|strong)>([^<>\n]*)<\/\1>/gi, '**$2**')
    .replace(/<h[1-6]\b[^<>]*>/gi, '\n# ').replace(/<li\b[^<>]*>/gi, '\n- ').replace(/<\/(h[1-6]|p|div|li|summary)>/gi, '\n')
    .replace(TAGS, '')
    .replace(/\[\s*(!\[[^\]]*\]\([^)]*\))\s*\]\([^)]*\)/g, '$1').replace(/(?<!!)\[\s*\]\([^)]*\)/g, '');
}

/** Pictures that are missing, or that come from a place the page does not allow, leave no trace. */
function picture(url, alt = '', kind = '') {
  return url && url.startsWith('https://') ? el('img' + kind, { alt, loading: 'lazy', referrerPolicy: 'no-referrer',
    onerror: event => event.target.remove(), src: url }) : null;
}

/** The part of Markdown that authors use most. Nothing of it is taken as HTML, so everything ends up as text. */
function markdown(source) {
  const nodes = [];
  let list = null;
  let code = null;
  let table = null;
  let lines = [];
  const paragraph = () => {
    if (lines.length) nodes.push(el('p', {}, lines.flatMap((line, i) => i ? [el('br'), ...inline(line)] : inline(line))));
    lines = [];
  };
  const text = fromHtml(source);
  for (const line of text.split(/\r?\n/)) {
    if (/^\s*(```|~~~)/.test(line)) {
      if (code) code = null;
      else { paragraph(); list = null; code = el('pre', { tabIndex: 0 }); nodes.push(code); }
      continue;
    }
    if (code) { code.append(line + '\n'); continue; }
    const clean = line.replace(/^\s*> ?/, '');
    if (/^\s*\|.*\|\s*$/.test(clean)) {
      paragraph(); list = null;
      if (/^[\s|:-]+$/.test(clean)) continue;
      if (!table) { table = el('table'); nodes.push(el('div.scroll', { tabIndex: 0 }, table)); }
      table.append(el('tr', {}, clean.trim().slice(1, -1).split(/(?<!\\)\|/).map(cell => el(table.rows.length ? 'td' : 'th', {}, inline(cell.trim())))));
      continue;
    }
    table = null;
    const heading = clean.match(/^\s*#{1,6}\s+(.*?)#*\s*$/);
    const item = clean.match(/^(\s*)(?:[-*+]|\d+[.)])\s+(.*)$/);
    if (heading) {
      paragraph(); list = null;
      nodes.push(el('p', {}, el('strong', {}, inline(heading[1]))));
    } else if (item) {
      paragraph();
      if (!list) nodes.push(list = el('ul'));
      list.append(el('li' + (item[1].length > 1 ? '.deeper' : ''), {}, inline(item[2])));
    } else if (!clean.trim() || /^\s*([-*_=]\s*){3,}$/.test(clean)) {
      paragraph(); list = null;
    } else if (list && /^\s/.test(clean)) {
      list.lastChild.append(' ', ...inline(clean.trim()));
    } else {
      list = null;
      lines.push(clean.trim());
    }
  }
  paragraph();
  return nodes;
}

const ENTITIES = { '&amp;': '&', '&lt;': '<', '&gt;': '>', '&quot;': '"', '&#39;': "'", '&nbsp;': ' ' };

function inline(text) {
  const nodes = [];
  const plain = part => part.replace(/&(amp|lt|gt|quot|#39|nbsp);/g, found => ENTITIES[found]).replace(/\\([\\`*_{}[\]()#+.!|<>~-])/g, '$1');
  const pattern = /!\[([^\]]*)\]\(<?([^)\s>]+)[^)]*\)|`([^`]+)`|\*\*(.+?)\*\*|\*([^\s*](?:[^*]*[^\s*])?)\*|\[([^\]]+)\]\(<?([^)\s>]+)[^)]*\)|(https:\/\/[^\s<>)\]]+)/g;
  let end = 0;
  for (const found of text.matchAll(pattern)) {
    nodes.push(plain(text.slice(end, found.index)));
    const [whole, alt, image, code, bold, slanted, label, address, bare] = found;
    if (image) nodes.push(picture(image, alt) || '');
    else if (code) nodes.push(el('code', {}, code));
    else if (bold) nodes.push(el('strong', {}, inline(bold)));
    else if (slanted) nodes.push(el('em', {}, inline(slanted)));
    else if (label) nodes.push(link(address, plain(label)) || plain(label));
    else nodes.push(link(bare, bare));
    end = found.index + whole.length;
  }
  nodes.push(plain(text.slice(end)));
  return nodes;
}

function more(plugin) {
  const id = 'p-' + plugin.name;
  const page = el('input', { id: id + '-page', value: plugin.page || '', type: 'url', placeholder: 'https://modrinth.com/plugin/…' });
  const save = source => act('source', { name: plugin.name, source }, 'source:' + plugin.name);
  const earlier = plugin.earlier_versions.length > 0 && choose(id + '-back', plugin.earlier_versions.map(file =>
    [file, file.replace(/-[0-9a-f]{8}\.jar$/, '')]), plugin.earlier_versions[0], () => {});
  return el('div.more', {},
    plugin.description && el('p', {}, plugin.description),
    plugin.open_source === 'source_available' && el('p.soft', {}, t.sourceAvailable, plugin.license && ` (${plugin.license})`),
    plugin.error && el('p.wrong', {}, t.failed(plugin.error)),
    plugin.error_count > 0 && errorsPanel(plugin.name, plugin.error_count),
    plugin.confirmed && changesPanel(plugin),
    el('div.row', {}, link(plugin.page, t.page), link(plugin.code, t.code),
      plugin.page && !plugin.confirmed && button(t.yes, () => save(plugin.source), '', 'source:' + plugin.name)),
    el('div.row', {},
      el('div', {}, el('label', { htmlFor: id + '-rule' }, t.rule), choose(id + '-rule', Object.entries(t.rules),
        plugin.own_policy ? plugin.policy : 'default', policy => act('policy', { name: plugin.name, policy }))),
      earlier && el('div', {}, el('label', { htmlFor: id + '-back' }, t.earlier), earlier),
      earlier && button(t.back, () => act('rollback', { name: plugin.name, backup: earlier.value }, 'rollback:' + plugin.name), '', 'rollback:' + plugin.name)),
    plugin.confirmed && el('div', {}, channelPicker(id + '-channel', t.channel, plugin.own_channel ? plugin.channel : 'default',
      Object.fromEntries(CHANNELS.map(channel => [channel, plugin.newest[channel] ? `${plugin.newest[channel].version}, ${ago(plugin.newest[channel].published)}` : t.channelNone])),
      channel => act('channel', { name: plugin.name, channel }), data.general_channel), el('p.soft', {}, t.channelHelp)),
    plugin.confirmed && forks(plugin, id),
    !plugin.fork_of && el('div.row', {}, el('div.wide', {}, el('label', { htmlFor: id + '-page' }, t.source), page),
      button(t.save, () => save(page.value), '', 'source:' + plugin.name), button(t.search, () => save(''), '.plain')));
}

const forking = new Set();

async function follow(name, source) {
  if (!await act('fork', { name, source }, 'fork:' + name)) return;
  forking.delete(name);
  draw();
  say(source ? t.forkUsed : t.forkLeft);
}

function originalOf(source) {
  const [where, name] = source.split(/:(.*)/s);
  return `${name} (${t.sites[where]})`;
}

function forks(plugin, id) {
  if (plugin.fork_of) {
    return el('div.row', {}, el('p.wide', {}, t.forkOf(originalOf(plugin.fork_of))), button(t.forkBack, () => follow(plugin.name, ''), '', 'fork:' + plugin.name));
  }
  const open = forking.has(plugin.name);
  return el('div.panel', {}, el('div', {}, el('button', { type: 'button', id: id + '-forks', 'aria-expanded': String(open),
    onclick: () => { open ? forking.delete(plugin.name) : forking.add(plugin.name); draw(); } }, t.forkShow)),
  open && el('p.soft', {}, t.forkHelp),
  open && panel('forks:' + plugin.name, 'forks?name=' + encodeURIComponent(plugin.name), answer => answer.forks.length
    ? el('ul.forks', {}, answer.forks.map(fork => el('li', {}, el('div', {}, link(fork.page, fork.source.replace('github:', '')),
      el('small', {}, [t.stars(fork.stars), t.updatedAgo(ago(fork.changed)), fork.version || t.forkNoFile].filter(Boolean).join(' · '), mark(fork.channel))),
    fork.version && el('button', { type: 'button', onclick: () => follow(plugin.name, fork.source) }, t.forkUse))))
    : el('p.soft', {}, t.forkNone)),
  open && forkForm(plugin, id));
}

function forkForm(plugin, id) {
  const page = el('input', { id: id + '-fork', type: 'url', required: true, placeholder: 'https://github.com/…' });
  return el('form.row', { onsubmit: event => { event.preventDefault(); follow(plugin.name, page.value); } },
    el('div.wide', {}, el('label', { htmlFor: id + '-fork' }, t.forkPage), page), el('button', { disabled: locked() }, t.forkUse));
}

/** Kept, so that typing goes on where it was when the table is drawn again. */
const finder = el('input', { id: 'table-text', type: 'search', maxLength: 100, oninput: () => { table.text = finder.value; draw(); } });

function plugins() {
  const others = data.checked ? data.other_error_count : 0;
  const ready = data.plugins.some(p => p.policy !== 'ignore' && !p.waiting && p.update && p.update.installable);
  const { unknown, ...codes } = t.open;
  const list = sorted(matching());
  const columns = table.order.filter(name => table.shown.includes(name));
  const filtered = Object.keys(TESTS).some(name => table[name]);
  const direction = table.down ? 'descending' : 'ascending';
  return el('section', {}, el('h2', {}, t.plugins),
    el('div.row.tools', {},
      el('div.wide', {}, el('label', { htmlFor: 'table-text' }, t.find), finder),
      tableFilter('state', t.stateFilters), tableFilter('code', { ...codes, unknown }), tableFilter('site', t.sites), tableFilter('channel', t.channels),
      el('div.narrow', {}, el('label', { htmlFor: 'table-sort' }, t.sortBy), el('div.pair', {},
        el('select', { id: 'table-sort', onchange: event => setTable({ sort: event.target.value, down: false }) },
          table.order.map(name => el('option', { value: name, selected: name === table.sort }, t.columns[name]))),
        el('button', { type: 'button', id: 'table-down', 'aria-label': t[direction], onclick: () => setTable({ down: !table.down }) }, table.down ? '↓' : '↑'))),
      el('button', { type: 'button', id: 'pick', 'aria-expanded': String(table.picking), onclick: () => { table.picking = !table.picking; draw(); } }, t.pickColumns),
      ready && button(t.updateAll, () => update({ all: true }), '.main', 'update:')),
    table.picking && columnPicker(),
    !data.log_readable && table.state === 'problems' && el('p.soft', {}, t.noLog),
    data.plugins.length > 0 && el('p.soft.count', { role: 'status' }, t.found(list.length, data.plugins.length), ' ',
      filtered && el('button.plain', { type: 'button', onclick: () => { Object.assign(table, { text: '', state: '', code: '', site: '', channel: '' }); finder.value = ''; draw(); } }, t.clear)),
    el('div.sheet.list', { id: 'list' }, list.length ? el('table', {},
      el('thead', {}, el('tr', {}, columns.map(name => el('th', { scope: 'col', 'aria-sort': name === table.sort ? direction : 'none' },
        el('button.plain', { type: 'button', id: 'sort-' + name, onclick: () => sortBy(name) }, t.columns[name],
          el('span', { 'aria-hidden': 'true' }, name === table.sort ? table.down ? ' ↓' : ' ↑' : '')))),
      el('th', { scope: 'col' }, el('span.unseen', {}, t.actions)))),
      el('tbody', {}, list.flatMap(plugin => pluginRows(plugin, columns)).filter(Boolean)))
      : data.checked ? el('p.empty', {}, t.nothing) : el('div.empty', {}, spinner(t.never))),
    others > 0 && (!filtered || table.state === 'problems') && el('div.sheet.others', {}, otherErrors(others)));
}

function otherErrors(count) {
  const open = opened.has('');
  return el('div.plugin', {}, el('div.name', {}, t.otherErrors), el('div', {}, el('small.wrong', {}, t.errors(count))),
    el('div.about', {}, el('small', {}, t.otherHelp)),
    el('div.act', {}, el('button.plain', { type: 'button', 'aria-expanded': String(open), 'aria-label': `${open ? t.close : t.details}: ${t.otherErrors}`,
      onclick: () => { open ? opened.delete('') : opened.add(''); draw(); } }, open ? t.close : t.details)),
    open && el('div.more', {}, errorsPanel('', count)));
}

function copyable(text) {
  return button(t.copy, () => navigator.clipboard.writeText(text).then(() => say(t.copied)));
}

/** Kept for the same reason as the password fields. */
const githubToken = el('input', { id: 'github', type: 'password', autocomplete: 'off', maxLength: 1000, required: true });

function githubForm() {
  const save = async (token, done) => {
    if (await act('github-token', { token })) { githubToken.value = ''; say(done); }
  };
  return el('form', { onsubmit: event => { event.preventDefault(); save(githubToken.value, t.githubSaved); } },
    el('p.soft', {}, t.githubHelp, ' ', link('https://github.com/settings/personal-access-tokens/new?name=Pluginarr&contents=read', t.githubMake)),
    data.github.has_token && el('p', {}, t.githubHas),
    el('div.row', {}, el('div.wide', {}, el('label', { htmlFor: 'github' }, t.githubToken), githubToken),
      el('button', { disabled: locked() }, t.save),
      data.github.own_token && button(t.remove, () => save('', t.githubGone), '.plain')));
}

/** Its fields are kept, because the page is drawn again every few seconds. */
function passwordForm() {
  const field = (id, text, autocomplete) => {
    const input = el('input', { id, type: 'password', autocomplete, required: true, maxLength: 200 });
    return [input, el('div.wide', {}, el('label', { htmlFor: id }, text), input)];
  };
  const [now, nowRow] = field('pass-now', t.passNow, 'current-password');
  const [next, nextRow] = field('pass-new', t.passNew, 'new-password');
  const [again, againRow] = field('pass-again', t.passAgain, 'new-password');
  return el('form', {
    onsubmit: async event => {
      event.preventDefault();
      if (next.value !== again.value) { say(t.passDiffer); again.focus(); return; }
      if (await act('password', { current: now.value, password: next.value })) {
        passwords = null;
        key = null;
        draw();
        say(t.passDone);
      }
    },
  }, el('p', {}, el('strong', {}, t.pass)), el('p.soft', {}, t.passHelp),
  el('div.row', {}, nowRow, nextRow, againRow, el('button', {}, t.passSave)));
}

// A plugin's own file or repository

const MOST_UPLOAD = 100e6;
/** What became of the files that were sent last. It stays until it is closed. */
const own = { sending: null, results: [] };
const ownPage = el('input', { id: 'own-page', type: 'url', required: true, maxLength: 300, placeholder: 'https://github.com/…' });
const ownFiles = el('input', { id: 'own-files', type: 'file', accept: '.jar', multiple: true, hidden: true, onchange: () => {
  const files = [...ownFiles.files];
  ownFiles.value = '';
  sendFiles(files);
} });
const dropZone = el('div.drop', { hidden: true }, el('p'));
document.body.append(dropZone, ownFiles);

async function sendFile(file) {
  if (!file.name.toLowerCase().endsWith('.jar')) return { text: `${file.name}: ${t.notJar}`, wrong: true };
  if (file.size > MOST_UPLOAD) return { text: `${file.name}: ${t.tooLarge}`, wrong: true };
  try {
    data = await ask('upload', file);
    const result = data.result;
    return result.taken ? { text: t.took(result) } : { text: `${result.name}: ${translated(result.problem)}`, wrong: true, missing: result.missing };
  } catch (error) {
    if (error.signedOut) throw error;
    return { text: `${file.name}: ${error instanceof TypeError || error instanceof SyntaxError ? t.offline : translated(error.message)}`, wrong: true };
  }
}

async function sendFiles(files) {
  if (!data || !files.length) return;
  if (locked()) { say(data.checking ? t.waitCheck : t.loading); return; }
  busy = 'upload';
  const results = new Map();
  try {
    let left = files;
    // One file may need another that was dropped with it, so those go again once the others are there.
    while (left.length) {
      for (const [i, file] of left.entries()) {
        own.sending = t.uploading(file.name, i + 1, left.length);
        draw();
        results.set(file, await sendFile(file));
      }
      const again = left.filter(file => results.get(file).missing);
      if (again.length === left.length) break;
      left = again;
    }
  } catch (error) {
    trouble(error);
  } finally {
    busy = null;
    own.sending = null;
    own.results = [...results.values()];
    details.clear();
    if (data) draw();
  }
}

function sent() {
  if (own.sending) return el('div.waiting', { role: 'status' }, spinner(own.sending));
  return own.results.length > 0 && el('div.waiting', { role: 'status' },
    el('ul.sent', {}, own.results.map(result => el('li' + (result.wrong ? '.wrong' : ''), {}, result.text))),
    el('button.plain', { type: 'button', onclick: () => { own.results = []; draw(); } }, t.close));
}

async function installPage() {
  const answer = await act('install', { source: ownPage.value.trim() }, 'own-page');
  if (!answer) return;
  const result = answer.result;
  const fine = result.installed || result.followed;
  if (fine) ownPage.value = '';
  own.results = [{ text: result.installed ? t.wasInstalled(result.name, result.version) : result.followed ? t.followed(result.name)
    : `${result.name}: ${translated(result.problem)}`, wrong: !fine }];
  draw();
}

function ownPlugin() {
  return el('section', {}, el('h2', {}, t.own), el('div.sheet.own', {},
    el('div', {}, el('strong', {}, t.ownFile), el('p', {}, button(t.ownPick, () => ownFiles.click(), '', 'upload')),
      el('p.soft', {}, t.ownDrop, ' ', t.ownHelp)),
    el('form', { onsubmit: event => { event.preventDefault(); installPage(); } },
      el('div.row', {}, el('div.wide', {}, el('label', { htmlFor: 'own-page' }, t.ownPage), ownPage),
        el('button' + (busy === 'own-page' ? '.busy' : ''), { disabled: locked() }, t.install)),
      el('p.soft', {}, t.ownPageHelp))));
}

const carriesFiles = event => data && event.dataTransfer && [...event.dataTransfer.types].includes('Files');
addEventListener('dragover', event => {
  if (!carriesFiles(event)) return;
  event.preventDefault();
  event.dataTransfer.dropEffect = 'copy';
  dropZone.firstChild.textContent = t.dropHere;
  dropZone.hidden = false;
});
// Without a next element, the files have left the window.
addEventListener('dragleave', event => { if (!event.relatedTarget) dropZone.hidden = true; });
addEventListener('drop', event => {
  dropZone.hidden = true;
  if (!carriesFiles(event)) return;
  event.preventDefault();
  if (dialog.open) dialog.close();
  sendFiles([...event.dataTransfer.files]);
});

// Discover

const discover = { text: '', category: '', order: '', any: '', items: [], page: 0, pages: 0, failed: [], loading: false, problem: null, turn: 0, shown: '' };

/** The installed plugin that a search result stands for, if there is one. */
function mine(item) {
  const plain = name => name.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '') || name;
  return data.plugins.find(plugin => plugin.confirmed && plugin.source.toLowerCase() === item.source.toLowerCase()
    || plain(plugin.name) === plain(item.title));
}

async function search(page = 0) {
  const turn = ++discover.turn;
  Object.assign(discover, { items: [], failed: [], loading: true, problem: null, page });
  showResults();
  try {
    const { text, category, order, any } = discover;
    const found = await ask('search?' + new URLSearchParams({ text, category, order, any, page }));
    if (turn !== discover.turn) return;
    // A site that does not answer now can still have the later pages.
    const pages = found.failed.length && page ? Math.max(found.pages, discover.pages) : found.pages;
    Object.assign(discover, { items: found.plugins, pages, failed: found.failed });
  } catch (error) {
    if (turn !== discover.turn) return;
    if (error.signedOut) { trouble(error); return; }
    discover.problem = error instanceof TypeError || error instanceof SyntaxError ? t.offline : t.failed(error.message);
  }
  discover.loading = false;
  showResults();
}

/** Its parts are kept, because the page is drawn again every few seconds. */
function discoverView() {
  if (!discover.node) {
    let wait;
    const field = el('input', { id: 'search', type: 'search', value: discover.text, maxLength: 100, oninput: () => {
      clearTimeout(wait);
      wait = setTimeout(() => { if (discover.text !== field.value.trim()) { discover.text = field.value.trim(); search(); } }, 500);
    } });
    const pick = (name, label, options) => el('div', {}, el('label', { htmlFor: 'search-' + name }, label),
      el('select', { id: 'search-' + name, onchange: event => { discover[name] = event.target.value; search(); } },
        options.map(([value, text]) => el('option', { value, selected: value === discover[name] }, text))));
    discover.field = field;
    discover.results = el('div.results');
    discover.node = el('section', {}, el('h2', {}, t.views.discover),
      el('form.row.finder', { role: 'search', onsubmit: event => { event.preventDefault(); clearTimeout(wait); discover.text = field.value.trim(); search(); } },
        el('div.wide', {}, el('label', { htmlFor: 'search' }, t.searchFor), field),
        pick('category', t.category, Object.entries(t.categories)), pick('order', t.order, Object.entries(t.orders)),
        pick('any', t.fits, t.fitsOptions(data.server.minecraft)), el('button.main', {}, t.searchButton)),
      discover.results);
    search();
  }
  // Only when something changed, so that pictures do not blink.
  if (discover.shown !== resultsKey()) showResults();
  return discover.node;
}

function resultsKey() {
  return JSON.stringify([busy, data.checking, discover.items.map(item => { const have = mine(item); return have ? have.waiting || 1 : 0; })]);
}

function showResults() {
  if (!discover.results || !data) return;
  discover.shown = resultsKey();
  const placeholders = Array.from({ length: 6 }, () => el('div.card.empty-card', { 'aria-hidden': 'true' }, el('span'), el('span'), el('span')));
  discover.results.replaceChildren(...[
    discover.failed.map(site => el('p.soft', {}, t.siteFailed(site))),
    discover.problem && el('p.wrong', { role: 'alert' }, discover.problem),
    el('div.cards', { 'aria-busy': String(discover.loading) }, discover.items.map(card), discover.loading && placeholders),
    !discover.loading && !discover.problem && !discover.items.length && el('p.empty', {}, t.noResults),
    discover.pages > 1 && pageNumbers(),
  ].flat().filter(Boolean));
}

/** The first, the last and the ones around the current page, with gaps between them. */
function pageNumbers() {
  const last = discover.pages - 1;
  const near = [0, discover.page - 1, discover.page, discover.page + 1, last];
  const shown = [...new Set(near)].filter(page => page >= 0 && page <= last).sort((a, b) => a - b);
  const go = (page, text, more = {}) => el('button.plain', { type: 'button', onclick: () => {
    search(page);
    discover.node.scrollIntoView();
  }, ...more }, text);
  return el('nav.pages', { 'aria-label': t.pages },
    go(discover.page - 1, t.previous, { disabled: discover.page === 0, id: 'page-previous' }),
    shown.flatMap((page, i) => [i > 0 && page - shown[i - 1] > 1 && el('span.soft', { 'aria-hidden': 'true' }, '…'),
      go(page, String(page + 1), { 'aria-label': t.pageOf(page + 1, last + 1), 'aria-current': page === discover.page ? 'page' : 'false' })]),
    go(discover.page + 1, t.next, { disabled: discover.page >= last, id: 'page-next' }));
}

function icon(item) {
  const letter = el('span.icon', { 'aria-hidden': 'true' }, item.title.slice(0, 1).toUpperCase());
  const image = picture(item.icon);
  if (image) letter.append(image);
  return letter;
}

function installButton(item) {
  const have = mine(item);
  if (have) return el(have.waiting ? 'span.held' : 'span.soft', {}, have.state === 'new' ? t.pending : t.have);
  return button(t.install, () => install(item), '.main', 'install:' + item.source);
}

function siteOf(item) {
  return item.source.startsWith('modrinth:') ? 'Modrinth' : 'Hangar';
}

function card(item) {
  const count = new Intl.NumberFormat(language, { notation: 'compact' }).format(item.downloads);
  return el('article.card', {},
    icon(item),
    el('div', {}, el('h3', {}, el('button.title', { type: 'button', onclick: () => showPlugin(item) }, item.title)),
      item.author && el('small.soft', {}, t.by(item.author))),
    el('p', {}, item.description || ''),
    el('p.soft.facts', {}, [t.downloads(count), t.updatedAgo(ago(item.updated)), siteOf(item), item.open_source === 'open' && t.open.open].filter(Boolean).join(' · ')),
    el('div.act', {}, installButton(item)));
}

async function install(item) {
  const answer = await act('install', { source: item.source }, 'install:' + item.source);
  if (!answer) { refreshDialog(item); return; }
  const result = answer.result;
  if (result.installed) say(t.wasInstalled(result.name, result.version));
  showPlugin(item, result.installed ? null : result, result.installed);
}

const dialog = el('dialog', { onclick: event => { if (event.target === dialog) dialog.close(); }, onclose: () => { dialog.item = null; } });
document.body.append(dialog);

function refreshDialog(item) {
  if (dialog.open && dialog.item === item && dialog.button) dialog.button.replaceChildren(installButton(item));
}

/** Shows the whole description. After a try to install it, also what went wrong. */
async function showPlugin(item, refused = null, onlyIfOpen = false) {
  if (onlyIfOpen && !dialog.open) return;
  const problem = refused && el('div.panel', { role: 'alert' }, el('p.wrong', {}, translated(refused.problem)),
    el('div.row', {}, (refused.missing || []).map(name => el('button', { type: 'button', onclick: () => {
      dialog.close();
      discover.field.value = discover.text = name;
      search();
    } }, t.findMissing(name)))));
  if (dialog.open && dialog.item === item) {
    refreshDialog(item);
    dialog.problem.replaceChildren(...[problem].filter(Boolean));
    return;
  }
  dialog.item = item;
  dialog.button = el('div.act', {}, installButton(item));
  dialog.problem = el('div', {}, problem);
  const body = el('div.panel', {}, spinner(t.loading));
  dialog.replaceChildren(el('div.about-plugin', {},
    el('header', {}, icon(item), el('div', {}, el('h2', {}, item.title), item.author && el('p.soft', {}, t.by(item.author))),
      dialog.button, el('button.plain', { type: 'button', onclick: () => dialog.close() }, t.close)),
    dialog.problem, el('p', {}, item.description || ''), body));
  if (!dialog.open) dialog.showModal();
  dialog.scrollTop = 0;
  try {
    const about = await ask('about?source=' + encodeURIComponent(item.source));
    if (dialog.item !== item) return;
    if (!about.release && !mine(item)) dialog.button.replaceChildren();
    const minecraft = data.server.minecraft;
    body.replaceChildren(...[
      about.pictures.length > 0 && el('div.gallery', { tabIndex: 0 }, about.pictures.map(shot => picture(shot.url, shot.title || ''))),
      el('p', {}, about.release ? [t.willInstall(about.release.version, ago(about.release.published)), mark(about.release.channel)] : t.noneFits(minecraft, about.highest_minecraft)),
      el('p', {}, t.open[about.open_source], about.license && ` (${about.license})`),
      el('div.row', {}, link(about.page, siteOf(item)), link(about.code, t.code), Object.entries(t.links).map(([name, text]) => link(about[name], text))),
      about.release && !mine(item) && el('p.soft', {}, t.trust),
      el('div.notes.long', {}, markdown(about.body))].filter(Boolean));
  } catch (error) {
    if (error.signedOut) { dialog.close(); trouble(error); return; }
    body.replaceChildren(el('p.wrong', {}, error instanceof TypeError || error instanceof SyntaxError ? t.offline : t.failed(error.message)));
  }
}

function views() {
  return el('nav.views', {}, Object.entries(t.views).map(([name, text]) =>
    el('a', { href: '#' + name, 'aria-current': name === view ? 'page' : 'false' }, text)), languages('top-language', true));
}

window.addEventListener('hashchange', () => {
  view = viewOf(location.hash);
  dialog.close();
  if (data) draw();
  scrollTo(0, 0);
});

function setTheme(theme) {
  theme ? localStorage.setItem('theme', theme) : localStorage.removeItem('theme');
  useTheme();
}

function settings() {
  passwords = passwords || passwordForm();
  const { default: _, ...rules } = t.rules;
  const own = data.plugins.filter(plugin => plugin.own_channel).length;
  const group = (title, ...rows) => el('section', {}, el('h2', {}, title), el('div.sheet', {}, rows));
  return [
    group(t.appearance, el('div.row', {},
      el('div', {}, el('label', { htmlFor: 'theme' }, t.theme), el('select', { id: 'theme', onchange: event => setTheme(event.target.value) },
        Object.entries(t.themes).map(([value, text]) => el('option', { value, selected: value === (localStorage.getItem('theme') || '') }, text)))),
      el('div', {}, el('label', { htmlFor: 'language' }, t.language), languages('language')))),
    group(t.rule, el('div.row', {}, el('div', {}, el('label', { htmlFor: 'general' }, t.general),
      choose('general', Object.entries(rules), data.general_policy, policy => act('policy', { policy }))),
    el('p.soft.wide', {}, t.generalHelp))),
    group(t.channel, el('div', {}, channelPicker('everyone', t.channelAll, data.general_channel, t.channelMeans, channel => act('channel', { channel })),
      el('p.soft', {}, t.channelHelp)),
    own > 0 && el('div.row', {}, el('p.wide', {}, t.channelOwn(own)), button(t.channelEvery, async () => {
      if (await act('channel', { channel: data.general_channel, every_plugin: true }, 'every')) say(t.channelEveryDone);
    }, '', 'every')),
    el('p.soft', {}, el('a', { href: '#mine' }, t.channelPaper))),
    group(t.restart, el('div.row', {}, el('div', {}, el('label', { htmlFor: 'allow' }, t.restartRow),
      choose('allow', [['1', t.on], ['', t.off]], data.can_restart ? '1' : '', value => act('allow-restart', { allowed: !!value }))),
    el('p.soft.wide', {}, t.restartOff))),
    group('GitHub', githubForm()),
    group('MCP',
      el('div.row', {}, el('div.wide', {}, el('label', {}, t.mcp), el('span.mono', {}, data.mcp_address),
        el('p.soft', {}, t.mcpHelp)), window.isSecureContext && copyable(data.mcp_address)),
      el('div.row', {}, el('div.wide', {}, el('label', {}, t.key), key && el('span.mono', {}, key), key && el('p.soft', {}, t.keyOnce)),
        key ? window.isSecureContext && copyable(key) : button(data.has_key ? t.replaceKey : t.newKey, async () => {
          const answer = await act('key', {});
          if (answer) { key = answer.key; draw(); }
        }, '', 'key'))),
    group(t.access, passwords, el('div.row', {}, button(t.leave, async () => {
      try { await ask('logout', {}); } catch (error) { if (!error.signedOut) { trouble(error); return; } }
      data = null; key = null; passwords = null;
      signIn();
    }))),
  ];
}

function draw() {
  document.documentElement.lang = language;
  if (!data) return;
  const focused = document.activeElement && document.activeElement.id;
  const waiting = data.plugins.filter(plugin => plugin.waiting).length;
  if (data.checked !== drawnCheck) {
    drawnCheck = data.checked;
    panels.clear();
  }
  const aside = document.getElementById('list')?.scrollLeft || 0;
  app.replaceChildren(header(), views(), el('main.wrap', {},
    asking && restartPanel(),
    data.checking && progress(),
    data.github.limited_until && new Date(data.github.limited_until) > new Date() && el('div.waiting', { role: 'status' },
      el('span', {}, t.githubLimit(new Date(data.github.limited_until).toLocaleTimeString(language, { hour: '2-digit', minute: '2-digit' }))),
      !data.github.has_token && view !== 'settings' && el('a', { href: '#settings' }, t.githubAdd)),
    data.check_error && !data.checking && el('p.wrong', {}, t.checkFailed(data.check_error)),
    data.server.next && data.server.next.changes && el('div.waiting', { role: 'status' }, t.atNext(data.server.next.minecraft, data.server.next.build),
      !asking && waiting === 0 && button(t.restart, () => { asking = true; draw(); scrollTo(0, 0); })),
    waiting > 0 && el('div.waiting', { role: 'status' }, t.waitingTitle(waiting), !asking && button(t.restart, () => { asking = true; draw(); scrollTo(0, 0); })),
    sent(),
    view === 'discover' ? [ownPlugin(), discoverView()] : view === 'settings' ? settings() : [data.checked && upgrades(), plugins()]));
  const list = document.getElementById('list');
  if (list) list.scrollLeft = aside;
  if (dialog.open && !dialog.item) dialog.close();
  if (focused) document.getElementById(focused)?.focus();
}

setInterval(() => {
  // Not while someone is typing: drawing again would clear the field.
  const typing = document.activeElement && ['INPUT', 'SELECT'].includes(document.activeElement.tagName);
  if (data && !busy && !typing && !document.hidden && !data.checking) load(true);
}, 10000);

/** While a check runs, only its progress changes. The page is drawn again when it ends. */
setInterval(async () => {
  if (!data || !data.checking || busy) return;
  try {
    const fresh = await ask('overview', undefined, true);
    if (!data || busy) return;
    data = fresh;
    const shown = document.getElementById('progress');
    if (data.checking && shown) shown.replaceWith(progress());
    else draw();
  } catch (error) {
    if (error.signedOut) trouble(error);
  }
}, 1000);

app.replaceChildren(el('main.gate', {}, spinner(t.loading)));
load();

import { useStore } from '../../src/store'
import { useSettingsDataTransfer } from '../../src/lib/dataProgress'

if (window.OddlyAndroid) {
  const native = window.OddlyAndroid
  let lastCount = -1
  const update = () => {
    const state = useStore.getState()
    const count = state.tasks.filter((task) => task.status === 'running').length
      + state.agentConversations.reduce((total, conversation) => total + conversation.rounds.filter((round) => round.status === 'running').length, 0)
      + (state.batchProgress ? 1 : 0)
      + (useSettingsDataTransfer.getState().mode ? 1 : 0)
    if (count === lastCount) return
    lastCount = count
    void native.call('setBusy', { count }).catch(console.warn)
  }
  useStore.subscribe(update)
  useSettingsDataTransfer.subscribe(update)
  update()
  window.addEventListener('oddly-error', (event) => useStore.getState().showToast((event as CustomEvent<string>).detail, 'error'))
}

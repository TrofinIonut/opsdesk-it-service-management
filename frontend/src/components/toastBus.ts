export type ToastTone = 'success' | 'error' | 'info';

type ToastMessage = { message: string; tone: ToastTone };
let enqueue: ((toast: ToastMessage) => void) | null = null;

export function registerToastSink(sink: ((toast: ToastMessage) => void) | null) {
  enqueue = sink;
}

export function pushToast(message: string, tone: ToastTone = 'info') {
  enqueue?.({ message, tone });
}

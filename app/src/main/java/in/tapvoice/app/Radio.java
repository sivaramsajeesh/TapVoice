package in.tapvoice.app;

import android.bluetooth.*;
import java.io.*;
import java.util.UUID;

@android.annotation.SuppressLint("MissingPermission")
final class Radio implements CareLink.Transport {
  static final UUID ID = UUID.fromString("bdad687c-49ce-443a-86d3-fac1a5e118a2");
  final BluetoothAdapter adapter;
  final BluetoothDevice peer;
  volatile BluetoothServerSocket server;
  volatile BluetoothSocket socket;
  volatile boolean closed;
  Runnable listening;

  Radio(BluetoothAdapter a, BluetoothDevice p) {
    adapter = a;
    peer = p;
  }

  public void open() throws IOException {
    if (peer == null) {
      server = adapter.listenUsingRfcommWithServiceRecord("TapVoice Care", ID);
      if (closed) {
        close();
        throw new IOException();
      }
      if (listening != null) listening.run();
      socket = server.accept(180000);
      server.close();
      if (socket.getRemoteDevice().getBondState() != BluetoothDevice.BOND_BONDED) {
        close();
        throw new IOException();
      }
    } else {
      if (peer.getBondState() != BluetoothDevice.BOND_BONDED) throw new IOException();
      socket = peer.createRfcommSocketToServiceRecord(ID);
      if (!closed) socket.connect();
    }
    if (closed) {
      close();
      throw new IOException();
    }
  }

  public InputStream input() throws IOException {
    return socket.getInputStream();
  }

  public OutputStream output() throws IOException {
    return socket.getOutputStream();
  }

  public void close() throws IOException {
    closed = true;
    try {
      if (server != null) server.close();
    } finally {
      if (socket != null) socket.close();
    }
  }
}

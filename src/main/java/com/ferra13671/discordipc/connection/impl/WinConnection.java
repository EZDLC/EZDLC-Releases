package com.ferra13671.discordipc.connection.impl;

import com.ferra13671.discordipc.connection.Connection;
import com.ferra13671.discordipc.connection.packet.S2CPacket;
import com.google.gson.JsonParser;
import com.ferra13671.discordipc.connection.packet.opcode.Opcode;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.function.Consumer;

public class WinConnection extends Connection {
    private final RandomAccessFile raf;

    public WinConnection(String name, Consumer<S2CPacket> callback) throws IOException {
        super(callback);
        this.raf = new RandomAccessFile(name, "rw");

        Thread thread = new Thread(this::run);
        thread.setName("Discord IPC - Read thread");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    protected void write(ByteBuffer buffer) {
        try {
            raf.write(buffer.array());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void run() {
        ByteBuffer intB = ByteBuffer.allocate(4);

        try {
            while (true) {
                readFully(intB);
                Opcode opcode = Opcode.valueOf(Integer.reverseBytes(intB.getInt(0)));

                readFully(intB);
                int length = Integer.reverseBytes(intB.getInt(0));

                ByteBuffer dataB = ByteBuffer.allocate(length);
                readFully(dataB);
                String data = Charset.defaultCharset().decode(dataB.rewind()).toString();

                callback.accept(opcode.toPacketFunction.apply(JsonParser.parseString(data).getAsJsonObject()));
            }
        } catch (Exception ignored) {}
    }

    private void readFully(ByteBuffer buffer) throws IOException {
        buffer.rewind();

        while (raf.length() < buffer.remaining()) {
            Thread.onSpinWait();
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }

        while (buffer.hasRemaining()) raf.getChannel().read(buffer);
    }

    @Override
    public void close() {
        try {
            raf.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}

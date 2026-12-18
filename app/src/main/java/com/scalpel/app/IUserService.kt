package com.scalpel.app

import android.os.Binder
import android.os.IBinder
import android.os.Parcel

/**
 * Hand-written Binder contract for the Shizuku user service.
 * (Equivalent to the AIDL generated code; avoids the AIDL tool entirely.)
 *
 * Transaction 16777114 (destroy) is reserved by the Shizuku server.
 */
interface IUserService {
    fun run(cmd: String): String
    fun asBinder(): IBinder

    companion object {
        const val DESCRIPTOR = "com.scalpel.app.IUserService"
        const val TRANSACTION_RUN = IBinder.FIRST_CALL_TRANSACTION
        const val TRANSACTION_DESTROY = 16777114

        fun asInterface(binder: IBinder): IUserService = Proxy(binder)
    }

    private class Proxy(private val binder: IBinder) : IUserService {
        override fun asBinder(): IBinder = binder

        override fun run(cmd: String): String {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(DESCRIPTOR)
                data.writeString(cmd)
                binder.transact(TRANSACTION_RUN, data, reply, 0)
                reply.readException()
                return reply.readString() ?: ""
            } finally {
                reply.recycle()
                data.recycle()
            }
        }
    }

    abstract class Stub : Binder() {
        abstract fun run(cmd: String): String
        open fun destroy() {}

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                TRANSACTION_DESTROY -> {
                    destroy()
                    true
                }
                TRANSACTION_RUN -> {
                    data.enforceInterface(DESCRIPTOR)
                    val cmd = data.readString() ?: ""
                    val res = run(cmd)
                    if (reply != null) {
                        reply.writeNoException()
                        reply.writeString(res)
                    }
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }
    }
}

package ganesh.gfx.dalal.shizuku

import android.os.Parcel
import android.os.Parcelable

data class OperationResult(
    val success: Boolean,
    val exitCode: Int,
    val message: String
) : Parcelable {

    constructor(parcel: Parcel) : this(
        success = parcel.readInt() != 0,
        exitCode = parcel.readInt(),
        message = parcel.readString().orEmpty()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(if (success) 1 else 0)
        parcel.writeInt(exitCode)
        parcel.writeString(message)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<OperationResult> {
        override fun createFromParcel(parcel: Parcel): OperationResult = OperationResult(parcel)
        override fun newArray(size: Int): Array<OperationResult?> = arrayOfNulls(size)
    }
}

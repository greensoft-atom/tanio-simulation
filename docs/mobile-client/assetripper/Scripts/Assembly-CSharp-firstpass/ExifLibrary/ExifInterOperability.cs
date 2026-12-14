namespace ExifLibrary;

public struct ExifInterOperability(ushort tagid, ushort typeid, uint count, byte[] data)
{
	private ushort mTagID = tagid;

	private ushort mTypeID = typeid;

	private uint mCount = count;

	private byte[] mData = data;

	public ushort TagID => mTagID;

	public ushort TypeID => mTypeID;

	public uint Count => mCount;

	public byte[] Data => mData;

	public override string ToString()
	{
		return $"Tag: {mTagID}, Type: {mTypeID}, Count: {mCount}, Data Length: {mData.Length}";
	}
}

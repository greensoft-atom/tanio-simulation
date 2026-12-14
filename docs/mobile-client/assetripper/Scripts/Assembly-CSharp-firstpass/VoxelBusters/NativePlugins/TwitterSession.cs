namespace VoxelBusters.NativePlugins;

public class TwitterSession : TwitterAuthSession
{
	public string UserName { get; protected set; }

	protected TwitterSession()
	{
		UserName = null;
	}

	public override string ToString()
	{
		return $"[TwitterSession: AuthToken={base.AuthToken}, AuthTokenSecret={base.AuthTokenSecret}, UserName={UserName}, UserID={base.UserID}]";
	}
}

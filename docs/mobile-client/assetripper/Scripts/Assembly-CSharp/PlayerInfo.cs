public class PlayerInfo
{
	public int ID;

	public string displayName;

	public AllReferencesManager referencesManager;

	public PlayerInfo(int ID, string name, AllReferencesManager referencesManager)
	{
		this.ID = ID;
		displayName = name;
		this.referencesManager = referencesManager;
	}
}

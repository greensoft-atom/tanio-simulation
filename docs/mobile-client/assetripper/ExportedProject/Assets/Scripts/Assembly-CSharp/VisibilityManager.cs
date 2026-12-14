using UnityEngine;

public class VisibilityManager : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	public bool isVisible;

	public void OnBecameInvisible()
	{
		isVisible = false;
		if (localReferencesManager.isAI)
		{
			localReferencesManager.statsManager.OnBecameInvisible();
			localReferencesManager.upgradeManager.OnBecameInvisible();
		}
	}

	public void OnBecameVisible()
	{
		isVisible = true;
		if (localReferencesManager.isAI)
		{
			localReferencesManager.statsManager.OnBecameVisible();
			localReferencesManager.upgradeManager.OnBecameVisible();
		}
	}
}

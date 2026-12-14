using UnityEngine;

public class DiamondEnabler : MonoBehaviour
{
	public DiamondLogic diamondLogic;

	public Collider thisCollider;

	private void Awake()
	{
		diamondLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameInvisible()
	{
		diamondLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameVisible()
	{
		diamondLogic.enabled = true;
		thisCollider.enabled = true;
	}
}

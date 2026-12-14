using UnityEngine;

public class BulletMovement_Multiplayer : MonoBehaviour
{
	public BulletMovement bulletMovement;

	private bool canPlay;

	public void Begin(float speed)
	{
		bulletMovement.Init(speed);
		canPlay = true;
	}

	private void Update()
	{
		if (canPlay)
		{
			bulletMovement.NextMove();
		}
	}
}
